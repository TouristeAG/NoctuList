package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CloakroomTransitionsTest {
    private fun empty(number: Int = 37) = CloakroomTransitions.newNumber("org", "Groove", number, 10L)
    private fun active(number: Int = 37, uid: String = "04A31F22") =
        CloakroomTransitions.assign(empty(number), uid, 20L)

    @Test
    fun assignOnEmptyNumber() {
        val card = CloakroomTransitions.assign(empty(), "04:a3:1f:22:9b:80", 100L)
        assertEquals(CloakroomCardState.ACTIVE, card.state)
        assertTrue(card.formerCards.isEmpty())
        assertEquals("04A31F229B80", card.activeUid)
    }

    @Test
    fun replaceActiveCardKeepsOldAsFormer() {
        val card = CloakroomTransitions.assign(active(), "05B41F22", 100L)
        assertEquals(listOf(CloakroomFormerCard("04A31F22", 100L, "REPLACED")), card.formerCards)
    }

    @Test
    fun replaceLostCardClearsLoss() {
        val lost = CloakroomTransitions.declareLost(active(), "gone", 50L)!!
        val card = CloakroomTransitions.assign(lost, "05B41F22", 100L)
        assertEquals("LOST", card.formerCards.single().reason)
        assertEquals(0L, card.lostAt)
        assertEquals("", card.lostComment)
        assertEquals(CloakroomCardState.ACTIVE, card.state)
    }

    @Test
    fun declareLostKeepsActiveCard() {
        val base = active()
        val lost = CloakroomTransitions.declareLost(base, "  left at bar  ", 500L)!!
        assertEquals(base.activeUid, lost.activeUid)
        assertEquals(base.formerCardsJson, lost.formerCardsJson)
        assertEquals(base.cardLastModified, lost.cardLastModified)
        assertEquals(500L, lost.lostAt)
        assertEquals("left at bar", lost.lostComment)
    }

    @Test
    fun declareLostRefusedOnEmptyOrLost() {
        assertNull(CloakroomTransitions.declareLost(empty(), "", 100L))
        val lost = CloakroomTransitions.declareLost(active(), "", 100L)!!
        assertNull(CloakroomTransitions.declareLost(lost, "", 200L))
    }

    @Test
    fun cancelLossRestoresActive() {
        val base = active()
        val lost = CloakroomTransitions.declareLost(base, "x", 100L)!!
        val back = CloakroomTransitions.cancelLoss(lost, 200L)!!
        assertEquals(CloakroomCardState.ACTIVE, back.state)
        assertEquals(base.cardLastModified, back.cardLastModified)
        assertNull(CloakroomTransitions.cancelLoss(base, 300L))
    }

    @Test
    fun timestampsNeverGoBack() {
        val card = active().copy(cardLastModified = 5000)
        assertEquals(5001L, CloakroomTransitions.assign(card, "05B41F22", 1000L).cardLastModified)
    }

    @Test
    fun numbersToCreateEdgeCases() {
        assertTrue(CloakroomTransitions.numbersToCreate(5, 1, emptySet()).isEmpty())
        assertEquals(listOf(1, 2), CloakroomTransitions.numbersToCreate(-3, 2, emptySet()))
        assertEquals(listOf(1, 3, 5), CloakroomTransitions.numbersToCreate(1, 5, setOf(2, 4)))
        assertEquals(listOf(9998, 9999), CloakroomTransitions.numbersToCreate(9998, 12000, emptySet()))
        val big = CloakroomTransitions.numbersToCreate(1, 5000, emptySet())
        assertEquals(1000, big.size)
        assertEquals(1, big.first())
    }

    @Test
    fun parseManualUidCases() {
        assertEquals("04A31F22", CloakroomTransitions.parseManualUid("04:a3:1f:22"))
        assertEquals(14, CloakroomTransitions.parseManualUid("04 A3 1F 22 9B 80 11")?.length)
        assertNull(CloakroomTransitions.parseManualUid("xyz"))
        assertNull(CloakroomTransitions.parseManualUid("04A3"))
        assertNull(CloakroomTransitions.parseManualUid("04A31F2"))
    }

    @Test
    fun assignCheckCases() {
        val target = active(37, "04A31F22")
        val other = active(38, "05B41F22")
        val withFormer = CloakroomTransitions.assign(active(39, "06C51F22"), "07D61F22", 100L)
        val targetWithFormer = CloakroomTransitions.assign(target, "08E71F22", 100L)
        val all = listOf(target, other, withFormer)

        assertEquals(CloakroomAssignCheck.Unchanged, checkCloakroomAssign(all, target, "04a31f22"))
        assertIs<CloakroomAssignCheck.ActiveElsewhere>(checkCloakroomAssign(all, target, "05B41F22"))
        assertIs<CloakroomAssignCheck.ActiveElsewhere>(checkCloakroomAssign(all, target, "05B41F22AABBCC"))
        assertEquals(
            other,
            (checkCloakroomAssign(all, target, "05B41F22") as CloakroomAssignCheck.ActiveElsewhere).owner,
        )
        assertIs<CloakroomAssignCheck.FormerOf>(checkCloakroomAssign(all, target, "06C51F22"))
        assertEquals(
            CloakroomAssignCheck.Ok,
            checkCloakroomAssign(listOf(targetWithFormer, other), targetWithFormer, "04A31F22"),
        )
        assertEquals(CloakroomAssignCheck.Ok, checkCloakroomAssign(all, target, "AABBCCDD"))
    }

    @Test
    fun lossTargetCases() {
        val lost = CloakroomTransitions.declareLost(active(38, "05B41F22"), "", 100L)!!
        val cards = listOf(empty(36), active(37), lost)
        assertEquals(CloakroomLossTarget.NotANumber, findCloakroomLossTarget(cards, ""))
        assertEquals(CloakroomLossTarget.NotANumber, findCloakroomLossTarget(cards, "12a"))
        assertEquals(CloakroomLossTarget.UnknownNumber, findCloakroomLossTarget(cards, "99"))
        assertEquals(CloakroomLossTarget.NoCard, findCloakroomLossTarget(cards, "36"))
        assertEquals(CloakroomLossTarget.AlreadyLost, findCloakroomLossTarget(cards, "38"))
        assertIs<CloakroomLossTarget.Ok>(findCloakroomLossTarget(cards, " 37 "))
    }

    @Test
    fun withoutFormerRemovesMatchingOnly() {
        val card = CloakroomTransitions.assign(active(), "05B41F22", 100L)
        val cleaned = CloakroomTransitions.withoutFormer(card, "04a31f22", 200L)
        assertTrue(cleaned.formerCards.isEmpty())
        assertEquals(card.lossLastModified, cleaned.lossLastModified)
        assertEquals(200L, cleaned.cardLastModified)
    }
}
