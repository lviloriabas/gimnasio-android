package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class PredictiveNavigationTest {
    @Test fun androidOwnsTheRootAndTabsReturnToTraining() {
        assertNull(GymRoute().parent())
        for(tab in 1..3) assertEquals(GymRoute(),GymRoute(tab=tab).parent())
    }

    @Test fun settingsAndDirectLinksReturnToTheirActualSource() {
        val weight=GymRoute(tab=3)
        val settings=weight.copy(panel=1)
        for(panel in listOf(2,3,4,7)) {
            val nested=weight.copy(panel=panel,viaSettings=true)
            assertEquals(settings,nested.parent())
            assertNotEquals(settings.stateKey,nested.stateKey)
        }
        assertEquals(weight,settings.parent())
        assertEquals(weight,weight.copy(panel=4).parent())
        assertEquals(weight,weight.copy(panel=2).parent())
    }

    @Test fun aPreviewDoesNotConsumeTheEditorOrDateSelection() {
        val history=GymRoute(tab=1)
        val filtered=history.copy(day=22000L)
        val editor=filtered.copy(session="draft")
        repeat(3) { assertEquals(filtered,editor.parent()) }
        assertEquals("draft",editor.session)
        assertEquals(filtered,filtered.copy(panel=1).parent())
        assertNotEquals(history.stateKey,filtered.stateKey)
        assertEquals(history,filtered.parent())
        assertEquals(GymRoute(),history.parent())
    }

    @Test fun emptyProgramNameIsAnEditorAndStoredFilterDoesNotInterceptOtherTabs() {
        assertEquals(GymRoute(),GymRoute(program="").parent())
        val elsewhere=GymRoute(tab=2,day=22000L)
        assertEquals(0,elsewhere.parent()!!.tab)
        assertNull(elsewhere.parent()!!.parent())
    }
}
