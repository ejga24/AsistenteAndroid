package com.eliel.asistente

import android.bluetooth.BluetoothAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoModeTest {
    @Test fun knownProfilesAndFallback() {
        assertEquals(NexoMode.NORMAL, NexoMode.fromId(null))
        assertEquals(NexoMode.NORMAL, NexoMode.fromId("removed"))
        NexoMode.entries.forEach { mode -> assertEquals(mode, NexoMode.fromId(mode.id)) }
    }

    @Test fun workAndKioskRejectAutomaticCarMode() {
        assertFalse(NexoModeManager.canSwitchToCar(NexoMode.WORK))
        assertFalse(NexoModeManager.canSwitchToCar(NexoMode.KIOSK))
        assertTrue(NexoModeManager.canSwitchToCar(NexoMode.HOME))
        assertTrue(NexoModeManager.canSwitchToCar(NexoMode.NORMAL))
        assertTrue(NexoModeManager.canSwitchToCar(NexoMode.CAR))
    }

    @Test fun onlyTurningOffOrOffClearsAutomaticBluetoothState() {
        assertTrue(NexoCarBluetooth.isRadioGoingOff(BluetoothAdapter.STATE_TURNING_OFF))
        assertTrue(NexoCarBluetooth.isRadioGoingOff(BluetoothAdapter.STATE_OFF))
        assertFalse(NexoCarBluetooth.isRadioGoingOff(BluetoothAdapter.STATE_ON))
        assertFalse(NexoCarBluetooth.isRadioGoingOff(BluetoothAdapter.STATE_TURNING_ON))
        assertFalse(NexoCarBluetooth.isRadioGoingOff(BluetoothAdapter.ERROR))
    }

    @Test fun approvedDeviceMatchesAndGreetsOnlyOncePerConnection() {
        val configured = "AA:BB:CC:DD:EE:01"
        val other = "AA:BB:CC:DD:EE:02"
        assertEquals(NexoCarBluetooth.Event.IGNORE, NexoCarBluetooth.nextEvent(null, configured, false, true))
        assertEquals(NexoCarBluetooth.Event.IGNORE, NexoCarBluetooth.nextEvent(configured, other, false, true))
        assertEquals(NexoCarBluetooth.Event.CONNECTED, NexoCarBluetooth.nextEvent(configured, configured, false, true))
        assertEquals(NexoCarBluetooth.Event.IGNORE, NexoCarBluetooth.nextEvent(configured, configured, true, true))
        assertEquals(NexoCarBluetooth.Event.IGNORE, NexoCarBluetooth.nextEvent(configured, other, true, false))
        assertEquals(NexoCarBluetooth.Event.DISCONNECTED, NexoCarBluetooth.nextEvent(configured, configured, true, false))
        assertEquals(NexoCarBluetooth.Event.IGNORE, NexoCarBluetooth.nextEvent(configured, configured, false, false))
        assertEquals(NexoCarBluetooth.Event.CONNECTED, NexoCarBluetooth.nextEvent(configured, configured, false, true))
    }
}
