package com.prismplay.cast

import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.preferences.PlayerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CastStateAndBackupTest {

    @Test
    fun `sortDevicesByPreference pins connected device first and orders protocols properly`() {
        val dlnaA = CastDevice(id = "d1", name = "Bedroom Samsung", protocol = CastProtocol.DLNA)
        val castB = CastDevice(id = "c1", name = "Shield TV", protocol = CastProtocol.CHROMECAST)
        val dlnaConnected = CastDevice(
            id = "d2",
            name = "Zebra TV",
            protocol = CastProtocol.DLNA,
            isConnected = true
        )

        val dlnaFirst = CastManager.sortDevicesByPreference(
            devices = listOf(castB, dlnaA, dlnaConnected),
            preference = CastProtocolPreference.DLNA_FIRST
        )
        assertEquals(listOf("d2", "d1", "c1"), dlnaFirst.map { it.id })

        val castFirst = CastManager.sortDevicesByPreference(
            devices = listOf(dlnaA, castB, dlnaConnected),
            preference = CastProtocolPreference.CHROMECAST_FIRST
        )
        assertEquals(listOf("d2", "c1", "d1"), castFirst.map { it.id })
    }

    @Test
    fun `PrismBackupSerializer preserves all five cast settings in roundtrip`() {
        val original = PlayerSettings(
            castDiscoveryEnabled = false,
            castAutoDiscoverOnOpen = false,
            castStopDiscoveryOnClose = false,
            castPreferredProtocol = CastProtocolPreference.DLNA_FIRST.id,
            castDisconnectBehavior = CastDisconnectBehavior.KEEP_PLAYING_REMOTE.id
        )

        val json = PrismBackupSerializer.encodeSettingsToJson(original, exportedAtMs = 1_700_000_000_000L)
        assertTrue(json.contains("\"castDiscoveryEnabled\": false"))
        assertTrue(json.contains("\"castPreferredProtocol\": \"dlna\""))
        assertTrue(json.contains("\"castDisconnectBehavior\": \"keep_playing\""))

        val decoded = PrismBackupSerializer.decodeSettingsFromJson(json)
        assertTrue(decoded.isSuccess)
        val restored = decoded.getOrThrow()
        assertFalse(restored.castDiscoveryEnabled)
        assertFalse(restored.castAutoDiscoverOnOpen)
        assertFalse(restored.castStopDiscoveryOnClose)
        assertEquals(CastProtocolPreference.DLNA_FIRST.id, restored.castPreferredProtocol)
        assertEquals(CastDisconnectBehavior.KEEP_PLAYING_REMOTE.id, restored.castDisconnectBehavior)
    }

    @Test
    fun `CastPlaybackUiState flags reflect connection lifecycle accurately`() {
        val tv = CastDevice(id = "tv1", name = "Living Room TV", protocol = CastProtocol.CHROMECAST)

        val idle = CastPlaybackUiState()
        assertFalse(idle.isCastingActive)
        assertFalse(idle.isMediaActiveOnReceiver)

        val connecting = CastPlaybackUiState(
            connectionState = CastConnectionState.CONNECTING,
            activeDevice = tv
        )
        assertTrue(connecting.isCastingActive)
        assertFalse(connecting.isMediaActiveOnReceiver)

        val connected = CastPlaybackUiState(
            connectionState = CastConnectionState.CONNECTED,
            activeDevice = tv
        )
        assertTrue(connected.isCastingActive)
        assertTrue(connected.isMediaActiveOnReceiver)

        val errored = CastPlaybackUiState(
            connectionState = CastConnectionState.ERROR,
            activeDevice = tv,
            errorMessage = "Connection lost"
        )
        assertFalse(errored.isCastingActive)
        assertFalse(errored.isMediaActiveOnReceiver)
    }
}
