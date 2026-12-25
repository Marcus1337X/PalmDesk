package io.palmdesk

import android.view.KeyEvent
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

// WinPR uses bit 8 (KBDEXT) for the dedicated navigation cluster.
internal enum class DeskKey(val label: String,val vk: Int) {
    Esc("Esc",27), Tab("Tab",9), Ctrl("Ctrl",0xA2), Alt("Alt",0xA4),
    SelectAll("全选",65), Copy("复制",67), Paste("粘贴",86), Delete("删除",0x12E),
    Left("←",0x125), Up("↑",0x126), Down("↓",0x128), Right("→",0x127),
    Shift("Shift",0xA0), Win("Win",0x15B), Enter("回车",13), Backspace("退格",8),
    Home("Home",0x124), End("End",0x123), PageUp("PgUp",0x121), PageDown("PgDn",0x122),
    Cut("剪切",88), Undo("撤销",90), Redo("重做",89), Save("保存",83),
    Insert("Ins",0x12D), Space("空格",32), Find("查找",70), CapsLock("Caps",20),
    F1("F1",112), F2("F2",113), F3("F3",114), F4("F4",115),
    F5("F5",116), F6("F6",117), F7("F7",118), F8("F8",119),
    F9("F9",120), F10("F10",121), F11("F11",122), F12("F12",123);

    companion object {
        val defaults = listOf(Esc,Tab,Ctrl,Alt,SelectAll,Copy,Paste,Delete)
        val slots = defaults.indices.map { stringPreferencesKey("virtualKey$it") }

        fun at(p: Preferences,index: Int): DeskKey {
            val name = p[slots[index]] ?: return defaults[index]
            return entries.firstOrNull { it.name == name } ?: defaults[index]
        }

        fun arrow(code: Int): DeskKey? = when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> Left
            KeyEvent.KEYCODE_DPAD_RIGHT -> Right
            KeyEvent.KEYCODE_DPAD_UP -> Up
            KeyEvent.KEYCODE_DPAD_DOWN -> Down
            else -> null
        }
    }
}
