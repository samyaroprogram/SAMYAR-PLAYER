package com.samyar.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class PlaybackSyncGuardTest {
    private fun message(
        sequence: Long = 1L,
        command: SyncCommand = SyncCommand.PLAY,
        trackId: String? = "track-1",
        positionMs: Long = 0L,
        sessionId: String = "session-1",
        sentAtEpochMs: Long = NOW
    ) = PlaybackSyncMessage(sessionId, sequence, command, trackId, positionMs, sentAtEpochMs)

    @Test
    fun acceptsValidMessageAndRejectsReplayOrOutOfOrderSequence() {
        val guard = PlaybackSyncGuard("session-1")
        assertEquals(SyncValidationResult.Accepted, guard.validate(message(sequence = 4L), NOW))
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.REPLAYED_SEQUENCE),
            guard.validate(message(sequence = 4L), NOW)
        )
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.REPLAYED_SEQUENCE),
            guard.validate(message(sequence = 3L), NOW)
        )
        assertEquals(SyncValidationResult.Accepted, guard.validate(message(sequence = 5L), NOW))
    }

    @Test
    fun rejectsWrongSessionAndMissingTrackForTrackCommands() {
        val guard = PlaybackSyncGuard("session-1")
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.WRONG_SESSION),
            guard.validate(message(sessionId = "other"), NOW)
        )
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.MISSING_TRACK_ID),
            guard.validate(message(trackId = null), NOW)
        )
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.MISSING_TRACK_ID),
            guard.validate(message(command = SyncCommand.TRACK_CHANGED, trackId = " "), NOW)
        )
    }

    @Test
    fun rejectsInvalidPositionTrackIdAndSequence() {
        val guard = PlaybackSyncGuard("session-1")
        assertIs<SyncValidationResult.Rejected>(guard.validate(message(sequence = -1L), NOW))
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.INVALID_POSITION),
            guard.validate(message(positionMs = -1L), NOW)
        )
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.INVALID_POSITION),
            guard.validate(message(positionMs = 86_400_001L), NOW)
        )
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.INVALID_TRACK_ID),
            guard.validate(message(trackId = "x".repeat(513)), NOW)
        )
    }

    @Test
    fun rejectsStaleAndFutureMessagesOutsideConfiguredClockSkew() {
        val guard = PlaybackSyncGuard("session-1", maxClockSkewMs = 1_000L)
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.STALE_MESSAGE),
            guard.validate(message(sentAtEpochMs = NOW - 1_001L), NOW)
        )
        assertEquals(
            SyncValidationResult.Rejected(SyncRejectionReason.STALE_MESSAGE),
            guard.validate(message(sentAtEpochMs = NOW + 1_001L), NOW)
        )
        assertEquals(SyncValidationResult.Accepted, guard.validate(message(), NOW + 1_000L))
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
