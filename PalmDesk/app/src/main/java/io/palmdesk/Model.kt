package io.palmdesk

import android.app.Application
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.security.KeyStore
import java.util.UUID
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

@Entity
data class Device(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val host: String = "", val port: Int = 3389, val name: String = "",
    val user: String = "", val secret: String? = null
) {
    val title get() = name.ifEmpty { host }
}

@Dao
interface Devices {
    @Query("SELECT * FROM Device ORDER BY rowid DESC")
    fun observe(): Flow<List<Device>>
    @Upsert suspend fun save(d: Device)
    @Delete suspend fun delete(d: Device)
}

@Database(entities = [Device::class], version = 1, exportSchema = false)
abstract class DeskDatabase : RoomDatabase() {
    abstract fun devices(): Devices
}

private object Vault {
    private val key by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey("PalmDesk", null) ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("PalmDesk",
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
            generateKey()
        }
    }
    fun seal(id: String, password: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, key)
        updateAAD(id.toByteArray())
        Base64.encodeToString(iv + doFinal(password.toByteArray()), Base64.NO_WRAP)
    }
    fun open(d: Device): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        val data = Base64.decode(d.secret!!, Base64.NO_WRAP)
        init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
        updateAAD(d.id.toByteArray())
        doFinal(data, 12, data.size - 12).decodeToString()
    }
}

private val Context.settings by preferencesDataStore("settings")
enum class Option(val initial: Int = 0) {
    Theme, ScreenPrivacy(1), Awake(1), Udp, Haptic(1), Rotation, Custom, Width(1280), Height(960), Scale(100),
    Hardware(1), Pad(60), WheelWidth(40), Speed(10),
    Clipboard(1), Audio, Mic, NotificationAsked;
    val key = intPreferencesKey(name)
}
operator fun Preferences.get(o: Option) = this[o.key] ?: o.initial
fun Preferences.on(o: Option) = this[o] == 1

class DeskModel(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, DeskDatabase::class.java, "palm.db").build()
    private val store = app.settings
    val devices = db.devices().observe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val prefs = store.data.stateIn(viewModelScope, SharingStarted.Eagerly, emptyPreferences())
    val session = (app as PalmDeskApp).session
    private val temporary = mutableMapOf<String, String>()
    val errors = MutableSharedFlow<String>()

    fun set(o: Option, value: Int) = viewModelScope.launch { store.edit { it[o.key] = value } }
    internal fun setKey(index: Int,key: DeskKey) = viewModelScope.launch {
        store.edit { it[DeskKey.slots[index]] = key.name }
    }
    fun reset() = viewModelScope.launch { store.edit { it.clear() } }
    fun delete(d: Device) = viewModelScope.launch {
        db.devices().delete(d)
        temporary.remove(d.id)
    }
    fun save(d: Device, password: String?, persist: Boolean, done: () -> Unit) = viewModelScope.launch {
        try {
            val secret = when {
                !persist || password == "" -> null
                password == null -> d.secret
                else -> withContext(Dispatchers.IO) { Vault.seal(d.id, password) }
            }
            db.devices().save(d.copy(secret = secret))
            if (password != null || persist) temporary.remove(d.id)
            if (!persist && !password.isNullOrEmpty()) temporary[d.id] = password
            done()
        } catch (e: java.security.GeneralSecurityException) {
            errors.emit("无法加密凭据，请检查系统密钥库")
        }
    }
    fun login(d: Device) = viewModelScope.launch {
        if (session.device != null) return@launch
        session.device = d
        val password = try {
            if (d.secret == null) temporary.remove(d.id)
            else withContext(Dispatchers.IO) { Vault.open(d) }
        } catch (e: java.security.GeneralSecurityException) {
            errors.emit("无法解密已保存的凭据，请重新输入")
            null
        }
        if (session.device == d) session.prepare(d, password)
    }
    override fun onCleared() {
        if (!session.running) session.close()
        db.close()
    }
}
