package io.palmdesk

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class DeskKeyTest {
    @Test fun arrowsMapToExtendedWindowsVirtualKeys() {
        assertEquals(0x125,DeskKey.arrow(KeyEvent.KEYCODE_DPAD_LEFT)?.vk)
        assertEquals(0x126,DeskKey.arrow(KeyEvent.KEYCODE_DPAD_UP)?.vk)
        assertEquals(0x127,DeskKey.arrow(KeyEvent.KEYCODE_DPAD_RIGHT)?.vk)
        assertEquals(0x128,DeskKey.arrow(KeyEvent.KEYCODE_DPAD_DOWN)?.vk)
    }

    @Test fun allEightDefaultSlotsHaveUniqueActions() {
        assertEquals(8,DeskKey.defaults.size)
        assertEquals(8,DeskKey.defaults.map { it.name }.toSet().size)
    }
}
