package com.mdashen.niyaogansha.session

import org.junit.Assert.*
import org.junit.Test

class SessionRecordTest {
    @Test fun lockingWithoutStartingIsDistinctAndCannotBeOverwrittenByScreenEvent() {
        val record=SessionRecord("no-purpose",3,"解锁后悬浮窗",1_000)
            .finish(EndReason.INPUT_LOCKED,2_000,2_000)
        assertNull(record.purpose)
        assertNull(record.startedAt)
        assertEquals(0L,record.usedMs)
        assertEquals(0,record.extensions)
        assertNotEquals(EndReason.INPUT_SKIPPED,record.endReason)
        assertEquals(record,record.finish(EndReason.SCREEN_LOCKED,3_000,3_000))
    }
    private fun record() = SessionRecord("test",1,"测试",1_000,purpose="查路线",startedAt=1_000,
        initialMs=300_000,budgetMs=300_000,status=RecordStatus.RUNNING)

    @Test fun earlyLockStoresUsedAndRemainingIndependently() {
        val paused=SessionState().start("查路线",5,1_000).pause(31_000)
        val ended=record().capture(paused,90_000,2_000).finish(EndReason.SCREEN_LOCKED,2_000,2_000)
        assertEquals(30_000L,ended.usedMs)
        assertEquals(270_000L,ended.remainingMs)
        assertEquals(EndReason.SCREEN_LOCKED,ended.endReason)
        assertEquals(RecordStatus.ENDED,ended.status)
    }
    @Test fun laterLockCannotOverwriteExplicitEnding() {
        val ended=record().finish(EndReason.USER_FINISHED,2_000,2_000)
        assertEquals(ended,ended.finish(EndReason.SCREEN_LOCKED,3_000,3_000))
        assertEquals(1,ended.events.size)
    }
    @Test fun usedTimeIncludesOverduePromptAndDoesNotInferFromBudget() {
        val expired=SessionState().start("查路线",1,0).tick(60_000)
        assertEquals(80_000L,expired.used(80_000))
        val extended=expired.extend(90_000)
        val ended=record().capture(extended,120_000,2_000).finish(EndReason.USER_FINISHED,2_000,2_000)
        assertEquals(120_000L,ended.usedMs)
        assertEquals(270_000L,ended.remainingMs)
        assertEquals(360_000L,ended.budgetMs)
        assertEquals(1,ended.extensions)
    }
    @Test fun screenOffWithoutConfirmedLockDoesNotChargePausedTime() {
        val resumed=SessionState().start("查路线",5,1_000).pause(31_000).resume(100_000)
        assertEquals(40_000L,resumed.used(110_000))
        assertEquals(260_000L,resumed.remaining(110_000))
    }
    @Test fun skippedInputHasNoPurposeOrUsageButIsRecorded() {
        val skipped=SessionRecord("skip",2,"解锁后悬浮窗",1_000)
            .event(1_000,"目的输入已显示").finish(EndReason.INPUT_SKIPPED,2_000,2_000)
        assertNull(skipped.purpose)
        assertNull(skipped.startedAt)
        assertEquals(0L,skipped.usedMs)
        assertEquals(EndReason.INPUT_SKIPPED,skipped.endReason)
        assertEquals(2,skipped.events.size)
    }
    @Test fun interruptedSessionKeepsLastSnapshotWithoutInventingEndTime() {
        val saved=SessionState().start("查路线",5,0).snapshot(10_000).recovered()
        val ended=record().capture(saved,0,2_000).finish(EndReason.APP_INTERRUPTED,null,5_000,"最后快照",true)
        assertEquals(10_000L,ended.usedMs)
        assertEquals(290_000L,ended.remainingMs)
        assertNull(ended.endedAt)
        assertTrue(ended.estimated)
        assertEquals(2_000L,ended.checkpointAt)
    }
    @Test fun overtimeKeepsActualTimeAfterCountdownHasReachedZero() {
        val expired=SessionState().start("查路线",5,0).tick(300_000)
        val ended=record().capture(expired,320_000,2_000).finish(EndReason.REMINDER_DISMISSED,2_000,2_000)
        assertEquals(20_000L,ended.overtimeMs)
        assertEquals(0L,ended.remainingMs)
    }
}
