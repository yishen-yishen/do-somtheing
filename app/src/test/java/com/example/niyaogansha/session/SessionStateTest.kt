package com.example.niyaogansha.session

import org.junit.Assert.*
import org.junit.Test

class SessionStateTest {
    @Test fun delayedUiUsesDeadlineRatherThanTickCount() {
        val s=SessionState().start("回复消息",10,1000)
        assertEquals(512_345L,s.remaining(88_655))
        assertEquals(Phase.EXPIRED,s.tick(700_000).phase)
    }
    @Test fun unconfirmedScreenOffPausesWithoutChargingDarkTime() {
        val s=SessionState().start("查路线",5,100).pause(60_100)
        assertEquals(240_000L,s.remaining(999_999))
        val resumed=s.resume(1_000_000)
        assertEquals(239_000L,resumed.remaining(1_001_000))
        assertEquals(resumed,resumed.resume(1_200_000))
    }
    @Test fun duplicatedPauseAndResumeAreIdempotent() {
        val paused=SessionState().start("阅读",1,0).pause(10_000)
        assertEquals(paused,paused.pause(20_000))
        assertEquals(Phase.EXPIRED,paused.resume(0).tick(50_000).phase)
    }
    @Test fun cannotStartSecondSession() {
        val s=SessionState().start("阅读",1,0)
        assertThrows(IllegalStateException::class.java) {s.start("重复",1,0)}
    }
    @Test fun atMostOneExtension() {
        var s=SessionState().start("阅读",1,0).tick(60_000)
        s=s.extend(60_000).tick(360_000)
        assertEquals(1,s.extensions)
        assertThrows(IllegalStateException::class.java) {s.extend(360_000)}
    }
    @Test fun recoveryDoesNotInventTimeDuringProcessDeathOrReboot() {
        val checkpoint=SessionState("阅读",Phase.RUNNING,120_000,999_999,300_000,1)
        val restored=checkpoint.recovered()
        assertEquals(Phase.PAUSED,restored.phase)
        assertEquals(120_000L,restored.remaining(5_000_000))
        assertEquals(0L,restored.deadline)
    }
    @Test fun expiredStateRemainsExpiredAcrossScreenOffAndRecovery() {
        val s=SessionState().start("阅读",1,0).pause(60_001)
        assertEquals(Phase.EXPIRED,s.phase)
        assertEquals(s,s.resume(100_000).recovered())
    }
    @Test fun validateInputAndCeilingDisplay() {
        assertThrows(IllegalArgumentException::class.java) {SessionState().start("  ",10,0)}
        assertThrows(IllegalArgumentException::class.java) {SessionState().start("阅读",181,0)}
        assertEquals("01:00",formatTime(59_001))
        assertEquals("00:00",formatTime(-2))
        assertEquals("180:00",formatTime(10_800_000))
    }
}
