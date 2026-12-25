package io.palmdesk

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource

// Microsoft Fluent UI System Icons, 24 px. See assets/licenses/Fluent-LICENSE.txt.
object Glyph {
    val Folder @Composable get() = ImageVector.vectorResource(R.drawable.ic_folder)
    val Document @Composable get() = ImageVector.vectorResource(R.drawable.ic_document)
    val More @Composable get() = ImageVector.vectorResource(R.drawable.ic_more_horizontal)
    val Back @Composable get() = ImageVector.vectorResource(R.drawable.ic_arrow_left)
    val Settings @Composable get() = ImageVector.vectorResource(R.drawable.ic_settings)
    val DesktopWindows @Composable get() = ImageVector.vectorResource(R.drawable.ic_desktop)
    val Add @Composable get() = ImageVector.vectorResource(R.drawable.ic_add)
    val Edit @Composable get() = ImageVector.vectorResource(R.drawable.ic_edit)
    val SelectAll @Composable get() = ImageVector.vectorResource(R.drawable.ic_select_all)
    val Paste @Composable get() = ImageVector.vectorResource(R.drawable.ic_paste)
    val ContentCopy @Composable get() = ImageVector.vectorResource(R.drawable.ic_copy)
    val Delete @Composable get() = ImageVector.vectorResource(R.drawable.ic_delete)
    val TouchApp @Composable get() = ImageVector.vectorResource(R.drawable.ic_hand_point)
    val Keyboard @Composable get() = ImageVector.vectorResource(R.drawable.ic_keyboard)
    val GridView @Composable get() = ImageVector.vectorResource(R.drawable.ic_grid)
    val Check @Composable get() = ImageVector.vectorResource(R.drawable.ic_checkmark)
    val Clear @Composable get() = ImageVector.vectorResource(R.drawable.ic_dismiss)
    val ExpandMore @Composable get() = ImageVector.vectorResource(R.drawable.ic_chevron_down)
    val SwapVert @Composable get() = ImageVector.vectorResource(R.drawable.ic_arrow_sort)
    val Tune @Composable get() = ImageVector.vectorResource(R.drawable.ic_options)
    val Visibility @Composable get() = ImageVector.vectorResource(R.drawable.ic_eye)
    val VisibilityOff @Composable get() = ImageVector.vectorResource(R.drawable.ic_eye_off)
    val VolumeUp @Composable get() = ImageVector.vectorResource(R.drawable.ic_speaker_2)
    val ZoomIn @Composable get() = ImageVector.vectorResource(R.drawable.ic_zoom_in)
    val SettingsFilled @Composable get() = ImageVector.vectorResource(R.drawable.ic_settings_filled)
    val Devices @Composable get() = ImageVector.vectorResource(R.drawable.ic_devices_regular)
    val DevicesFilled @Composable get() = ImageVector.vectorResource(R.drawable.ic_devices_filled)
    val LockFilled @Composable get() = ImageVector.vectorResource(R.drawable.ic_lock_closed_filled)
    val KeyboardFilled @Composable get() = ImageVector.vectorResource(R.drawable.ic_keyboard_filled)
}
