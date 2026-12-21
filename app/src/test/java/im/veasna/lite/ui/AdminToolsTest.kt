package im.veasna.lite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminToolsTest {
    private fun tools(
        iAdmin: Boolean = true,
        iOwner: Boolean = true,
        v2: Boolean = true,
        admins: Int = 2,
        canClaimBack: Boolean = false,
        handOnLocked: Boolean = false,
        prevOwner: String = "",
        live: Boolean = true,
    ) = AdminTools(live, iAdmin, iOwner, allSupport = true, v2 = v2, adminCount = admins, canClaimBack = canClaimBack, handOnLocked = handOnLocked, prevOwner = prevOwner)

    @Test fun onlyTheOwnerRemovesAdminsOnceEveryAppSupportsIt() {
        assertEquals("remove", tools().member(me = false, admin = true, isOwner = false, root = "bb"))
        assertEquals("make", tools().member(me = false, admin = false, isOwner = false, root = "cc"))
        assertTrue(tools().makeOwner(me = false))
        assertFalse(tools().stepDown)
        val old = tools(v2 = false)
        assertEquals(null, old.member(me = false, admin = true, isOwner = false, root = "bb"))
        assertFalse(old.makeOwner(me = false))
        assertFalse(old.canTakeOut(admin = true, isOwner = false, root = "bb"))
    }

    @Test fun anAdminWhoIsNotTheOwnerRemovesNoAdmin() {
        val bob = tools(iOwner = false)
        assertEquals(null, bob.member(me = false, admin = true, isOwner = true, root = "aa"))
        assertFalse(bob.canTakeOut(admin = true, isOwner = true, root = "aa"))
        assertTrue(bob.canTakeOut(admin = false, isOwner = false, root = "cc"))
        assertFalse(bob.makeOwner(me = false))
        assertTrue(bob.stepDown)
    }

    @Test fun afterTheMembersReplacedTheOwner() {
        val made = tools(handOnLocked = true, prevOwner = "bb")
        assertFalse(made.makeOwner(me = false))
        assertEquals(null, made.member(me = false, admin = true, isOwner = false, root = "bb"))
        assertFalse(made.canTakeOut(admin = true, isOwner = false, root = "bb"))
        assertTrue(tools(iOwner = false, canClaimBack = true).claimBack)
        assertFalse(tools(iOwner = false, canClaimBack = true, v2 = false).claimBack)
    }

    @Test fun nothingAfterLeaving() {
        val gone = tools(live = false, canClaimBack = true)
        assertFalse(gone.inCharge || gone.stepDown || gone.claimBack || gone.makeOwner(me = false))
    }
}
