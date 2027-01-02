package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class SetTimingTest {
    private val start=fromSerial(46010.98)
    private val ex=Exercise("Press","Pecho",8,12,1.0,90,"",mapOf("Pecho" to 1.0))
    private val plan=Plan("Rutina","Torso",mapOf("Press" to 3))
    private val book=Book("","Rutina",listOf(plan),mapOf("Press" to ex),emptyList(),emptyList(),emptyList())
    private val set=PendingSet("Press",0,start,10.0,12)
    private val workout=Workout(plan,0,listOf(Entry("Press",0,emptyList())),pendingSet=set)
    private val state=State(book,Local(draft=workout,timer=true))
    private fun roundtrip(s:State)=readBackup(codec.encodeToString(s.snapshot()).byteInputStream()).restored()

    @Test fun notificationsCannotReplayOrSaveObsoleteInput() {
        val old=set.copy(kg=1.0)
        assertSame(state,state.confirmSet(old,start+1000,Timing.RECORDED))
        assertSame(state,state.confirmSet(set,start-1,Timing.MANUAL))
        assertSame(state,state.confirmSet(set,start+60000,Timing.MANUAL,start))
        val logged=state.confirmSet(set,start+40000,Timing.MANUAL)
        assertSame(logged,logged.confirmSet(set,start+100000,Timing.RECORDED))
        assertEquals(1,logged.local.draft!!.count)
        assertEquals(start+130000,logged.restEnd())
        assertEquals(0L,restSeconds(logged.restEnd(),start+300000))
        assertNull(logged.local.draft!!.pendingSet)
        assertNull(workout.clear().pendingSet)
        assertNull(workout.without("Press").pendingSet)
    }

    @Test fun twoRemindersSnoozeAndDisabledSettingsSurviveRestore() {
        val opts=ReminderOptions()
        val next=set.copy(index=1,opened=start+30000)
        val logged=state.confirmSet(set,next.opened,Timing.RECORDED)
        val base=logged.alertBase(next)
        assertEquals(start+120000,base)
        assertEquals(base+120000,next.nextAlert(opts,base))
        assertEquals(base+300000,next.copy(alerted=1).nextAlert(opts,base))
        assertEquals(0L,next.copy(alerted=2).nextAlert(opts,base))
        assertEquals(base+180000,next.copy(snooze=base+180000).nextAlert(opts,base))
        assertEquals(0L,next.nextAlert(opts.copy(enabled=false),base))
        assertEquals(set,roundtrip(state).local.draft!!.pendingSet)
        assertFalse(opts.copy(first=6).valid())
    }

    @Test fun switchingKeepsTheOriginalInputAndRequiresResolutionBeforeFinishing() {
        val paused=roundtrip(state.copy(local=state.local.pauseSet(set)))
        assertNull(paused.local.draft!!.pendingSet)
        val resumed=paused.local.resumeSet(set.exercise)
        assertEquals(set,resumed.draft!!.pendingSet)
        assertTrue(resumed.draft!!.paused.isEmpty())
        val logged=state.confirmSet(set,start+30000,Timing.RECORDED)
        val next=set.copy(index=1,opened=start+30000)
        val active=logged.copy(local=logged.local.copy(draft=logged.local.draft!!.copy(pendingSet=next)))
        assertSame(active,active.finishWorkout())
        val waiting=active.copy(local=active.local.pauseSet(next))
        assertSame(waiting,waiting.finishWorkout())
        assertTrue(waiting.local.draft!!.clear().paused.isEmpty())
        assertTrue(waiting.local.draft!!.without(set.exercise).paused.isEmpty())
    }

    @Test fun estimatesExcludeManualTimesAndNeedThreeObservations() {
        fun sample(i:Int,seconds:Int,source:Timing=Timing.RECORDED):Entry {
            val at=start-i*86400000L
            return Entry("Press",at,listOf(Lift(10.0,12.0,at+seconds*1000,openedAt=at,timing=source)))
        }
        val pair=listOf(sample(1,41),sample(2,38),sample(3,12,Timing.ESTIMATED),sample(4,500,Timing.MANUAL))
        val few=state.copy(book=book.copy(history=pair))
        assertNull(few.typicalTime(set))
        assertTrue(few.unusual(set,start+300000))
        val enough=state.copy(book=book.copy(history=pair+sample(5,400)))
        assertEquals(41000L,enough.typicalTime(set))
        assertFalse(enough.unusual(set,start+100000))
        assertTrue(enough.unusual(set,start+130000))
        assertFalse(enough.copy(local=state.local.copy(reminders=ReminderOptions(detect=false))).unusual(set,start+900000))
    }

    @Test fun timelineAndBackupPreserveEstimatesUntilCorrected() {
        val done=state.confirmSet(set,start+45000,Timing.ESTIMATED).finishWorkout()
        val saved=roundtrip(done)
        val rows=saved.history
        assertEquals(Timing.ESTIMATED,saved.logs[start]!!.events.single().timing)
        val corrected=rows.retime(rows.single(),0,start+36000)
        val updated=roundtrip(saved.correctSession(SessionRevision(rows,corrected)))
        val session=updated.workoutHistory().values.single().single()
        assertEquals(36L,session.duration)
        assertEquals(Timing.MANUAL,session.events.single().timing)
        assertEquals(start+36000,session.rows.single().sets.single().at)
    }

    @Test fun correctionsCannotPassAnotherSetAndSupportMidnight() {
        val first=Lift(10.0,12.0,start+10000,openedAt=start)
        val last=first.copy(at=start+2400000,openedAt=first.at)
        val row=Entry("Press",start,listOf(first,last))
        val rows=listOf(row)
        assertNotEquals(date(start),date(last.at))
        assertThrows(IllegalArgumentException::class.java) { rows.retime(row,0,last.at+1) }
        assertThrows(IllegalArgumentException::class.java) { rows.retime(row,1,first.at-1) }
        val revised=rows.retime(row,1,start+1800000)
        assertEquals(1800L,HistorySession(start,null,revised,revised.events()).duration)
        assertEquals(listOf(1790L),HistorySession(start,null,revised,revised.events()).withinExerciseIntervals(revised.single()))
        val original=State(book.copy(history=rows),Local())
        assertThrows(Conflict::class.java) { original.correctSession(SessionRevision(rows,revised),start+10000) }
    }
}
