package com.example.lambda_aaa.viewmodel

import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.Lottery
import com.example.lambda_aaa.model.LotteryRepository
import com.example.lambda_aaa.model.OwnerLotteriesViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerLotteriesViewModelTest {

    private val campsiteRepo = mockk<CampsiteRepository>()
    private val lotteryRepo = mockk<LotteryRepository>()
    private val viewModel = OwnerLotteriesViewModel(
        campsiteRepo = campsiteRepo,
        lotteryRepo = lotteryRepo
    )

    private val me = "owner-me"
    private val other = "owner-other"
    private val pineRidge = Campsite(cid = "c1", name = "Pine Ridge", ownerId = me)
    private val lakeview = Campsite(cid = "c2", name = "Lakeview", ownerId = other)

    // ---------- fake repository answers ----------

    private fun ownCampsites(vararg campsites: Campsite) {
        every { campsiteRepo.getOwnerCampsites(me, any()) } answers {
            secondArg<(Boolean, List<Campsite>, String?) -> Unit>()
                .invoke(true, campsites.toList(), null)
        }
    }

    private fun allLotteries(vararg lotteries: Lottery) {
        every { lotteryRepo.getAllLotteries(any()) } answers {
            firstArg<(Boolean, List<Lottery>, String?) -> Unit>()
                .invoke(true, lotteries.toList(), null)
        }
    }

    // Looks up campsites by ID, used for collaborators' campsites
    private fun campsiteLookup(vararg campsites: Campsite) {
        val byId = campsites.associateBy { it.cid }
        every { campsiteRepo.getCampsites(any(), any()) } answers {
            val ids = firstArg<Collection<String>>()
            secondArg<(Map<String, Campsite>) -> Unit>()
                .invoke(byId.filterKeys { it in ids })
        }
    }

    private fun lottery(
        id: String,
        campsiteIds: List<String>,
        ownerIds: List<String> = emptyList(),
        name: String = id
    ) = Lottery(campsiteIDs = campsiteIds, name = name, ownerIds = ownerIds, id = id, numWinners = 1)

    private fun shownIds() = viewModel.uiState.lotteries.map { it.lottery.id }

    // ---------- tests ----------

    @Test
    fun initialState_isLoading() =
        assertTrue(viewModel.uiState.isLoading)

    @Test
    fun load_showsLotteryIOwn() {
        ownCampsites(pineRidge)
        allLotteries(lottery("mine", listOf("c1"), listOf(me)))
        campsiteLookup()

        viewModel.load(me)

        assertEquals(listOf("mine"), shownIds())
        assertFalse(viewModel.uiState.isLoading)
        assertNull(viewModel.uiState.error)
    }

    @Test
    fun load_includesOlderLotteryWithoutOwnerIds() {
        ownCampsites(pineRidge)
        allLotteries(lottery("legacy", listOf("c1"), ownerIds = emptyList()))
        campsiteLookup()

        viewModel.load(me)

        assertEquals(listOf("legacy"), shownIds())
    }

    @Test
    fun load_excludesOtherOwnersLotteries() {
        ownCampsites(pineRidge)
        allLotteries(
            lottery("mine", listOf("c1"), listOf(me)),
            lottery("theirs", listOf("c2"), listOf(other))
        )
        campsiteLookup()

        viewModel.load(me)

        assertEquals(listOf("mine"), shownIds())
    }

    @Test
    fun load_includesLotteryWhereIAmOnlyACollaborator() {
        ownCampsites(pineRidge)
        allLotteries(lottery("shared", listOf("c2"), listOf(other, me)))
        campsiteLookup(lakeview)

        viewModel.load(me)

        assertEquals(listOf("shared"), shownIds())
        assertEquals("Lakeview", viewModel.uiState.lotteries.single().campsiteNames)
    }

    @Test
    fun load_sharedLottery_showsEveryCampsiteName() {
        ownCampsites(pineRidge)
        allLotteries(lottery("shared", listOf("c1", "c2"), listOf(me, other)))
        campsiteLookup(lakeview)

        viewModel.load(me)

        assertEquals("Pine Ridge, Lakeview", viewModel.uiState.lotteries.single().campsiteNames)
    }

    @Test
    fun load_onlyFetchesCampsitesIDontOwn() {
        ownCampsites(pineRidge)
        allLotteries(lottery("shared", listOf("c1", "c2"), listOf(me, other)))
        campsiteLookup(lakeview)

        viewModel.load(me)

        // One request, for only the campsite I don't own
        verify(exactly = 1) {
            campsiteRepo.getCampsites(match { it.toSet() == setOf("c2") }, any())
        }
    }

    @Test
    fun load_campsiteThatCannotBeFound_isLeftOutOfNames() {
        ownCampsites(pineRidge)
        allLotteries(lottery("mine", listOf("c1", "deleted-campsite"), listOf(me)))
        campsiteLookup() // nothing can be found

        viewModel.load(me)

        assertEquals("Pine Ridge", viewModel.uiState.lotteries.single().campsiteNames)
    }

    @Test
    fun load_sortsByNameIgnoringCase() {
        ownCampsites(pineRidge)
        allLotteries(
            lottery("1", listOf("c1"), listOf(me), name = "banana"),
            lottery("2", listOf("c1"), listOf(me), name = "Apple"),
            lottery("3", listOf("c1"), listOf(me), name = "cherry")
        )
        campsiteLookup()

        viewModel.load(me)

        assertEquals(
            listOf("Apple", "banana", "cherry"),
            viewModel.uiState.lotteries.map { it.lottery.name }
        )
    }

    @Test
    fun load_keepsOwnedCampsitesForCreateScreen() {
        ownCampsites(pineRidge)
        allLotteries()
        campsiteLookup()

        viewModel.load(me)

        assertEquals(listOf(pineRidge), viewModel.uiState.ownedCampsites)
    }

    @Test
    fun load_noLotteries_isEmptyWithoutError() {
        ownCampsites(pineRidge)
        allLotteries()
        campsiteLookup()

        viewModel.load(me)

        assertTrue(viewModel.uiState.lotteries.isEmpty())
        assertNull(viewModel.uiState.error)
    }

    @Test
    fun load_campsitesFail_setsError_andSkipsLotteries() {
        every { campsiteRepo.getOwnerCampsites(me, any()) } answers {
            secondArg<(Boolean, List<Campsite>, String?) -> Unit>().invoke(false, emptyList(), "offline")
        }

        viewModel.load(me)

        assertEquals("offline", viewModel.uiState.error)
        assertFalse(viewModel.uiState.isLoading)
        verify(exactly = 0) { lotteryRepo.getAllLotteries(any()) }
    }

    @Test
    fun load_lotteriesFail_setsError() {
        ownCampsites(pineRidge)
        every { lotteryRepo.getAllLotteries(any()) } answers {
            firstArg<(Boolean, List<Lottery>, String?) -> Unit>().invoke(false, emptyList(), null)
        }

        viewModel.load(me)

        assertEquals("Couldn't load lotteries", viewModel.uiState.error)
        assertFalse(viewModel.uiState.isLoading)
    }
}