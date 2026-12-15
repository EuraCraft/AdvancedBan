package me.leoko.advancedban.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PunishmentPlayTimeTest {

    private static final long MINUTE = 60_000L;

    @Test
    void tempMuteDoesNotElapseWhilePlayerIsOffline() {
        long start = 1_000_000L;
        Punishment mute = punishment(PunishmentType.TEMP_MUTE, start, start + 30 * MINUTE);

        assertEquals(30 * MINUTE, mute.getRemainingTime(start + 7 * 24 * 60 * MINUTE));
        assertFalse(mute.isExpired(start + 7 * 24 * 60 * MINUTE));
    }

    @Test
    void tempMuteOnlyConsumesConnectedSessionTime() {
        long start = 1_000_000L;
        Punishment mute = punishment(PunishmentType.TEMP_MUTE, start, start + 30 * MINUTE);

        mute.startActiveSession(start);
        assertEquals(20 * MINUTE, mute.getRemainingTime(start + 10 * MINUTE));

        mute.pauseActiveSession(start + 10 * MINUTE);
        assertEquals(20 * MINUTE, mute.getRemainingTime(start + 24 * 60 * MINUTE));

        mute.startActiveSession(start + 24 * 60 * MINUTE);
        assertTrue(mute.isExpired(start + 24 * 60 * MINUTE + 20 * MINUTE));
    }

    @Test
    void tempBanStillUsesWallClockTime() {
        long start = 1_000_000L;
        Punishment ban = punishment(PunishmentType.TEMP_BAN, start, start + 30 * MINUTE);

        ban.startActiveSession(start);

        assertFalse(ban.hasActiveSession());
        assertTrue(ban.isExpired(start + 30 * MINUTE));
    }

    @Test
    void temporaryWarningsAlsoUsePlayTime() {
        assertTrue(PunishmentType.TEMP_MUTE.usesPlayTime());
        assertTrue(PunishmentType.TEMP_WARNING.usesPlayTime());
        assertFalse(PunishmentType.TEMP_BAN.usesPlayTime());
        assertFalse(PunishmentType.TEMP_IP_BAN.usesPlayTime());
    }

    private Punishment punishment(PunishmentType type, long start, long end) {
        return new Punishment("Player", "uuid", "reason", "JUnit", type, start, end, null, -1);
    }
}
