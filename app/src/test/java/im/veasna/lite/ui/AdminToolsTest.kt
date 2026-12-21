package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminToolsTest {
    private fun tools(
        iAdmin: Boolean = true,
        iDisplaced: Boolean = false,
        v2: Boolean = true,
        admins: Int = 2,
        canTakeOver: Boolean = false,
        live: Boolean = true,
    ) = AdminTools(live, iAdmin, iDisplaced, allSupport = true, v2 = v2, adminCount = admins, canTakeOver = canTakeOver)

    @Test fun removeAdminAndStepDownWaitForEveryApp() {
        assertEquals("remove", tools().member(me = false, admin = true))
        assertEquals("make", tools().member(me = false, admin = false))
        assertTrue(tools().stepDown)
        val old = tools(v2 = false)
        assertEquals(null, old.member(me = false, admin = true))
        assertFalse(old.stepDown)
        assertFalse(old.canTakeOut(admin = true, displaced = false))
    }

    @Test fun theLastAdminStays() {
        assertFalse(tools(admins = 1).stepDown)
        assertFalse(tools(admins = 1).canTakeOut(admin = true, displaced = false))
    }

    @Test fun takeOverAndTakeBack() {
        val member = tools(iAdmin = false, admins = 1, canTakeOver = true)
        assertTrue(member.takeOver)
        assertFalse(member.inCharge)
        assertFalse(tools(iAdmin = false, admins = 1, canTakeOver = true, v2 = false).takeOver)
        val away = tools(iAdmin = false, iDisplaced = true, admins = 1)
        assertTrue(away.takeBack)
        assertTrue(away.inCharge)
    }

    @Test fun someoneTakenOverFromCantBeTakenOut() {
        assertFalse(tools().canTakeOut(admin = false, displaced = true))
    }

    @Test fun nothingAfterLeaving() {
        val gone = tools(live = false, canTakeOver = true)
        assertFalse(gone.inCharge || gone.stepDown || gone.takeOver || gone.takeBack)
    }
}
