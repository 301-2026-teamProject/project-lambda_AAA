package com.example.lambda_aaa.viewmodel

import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.DateRange
import com.example.lambda_aaa.model.EntrantLotteriesViewModel
import com.example.lambda_aaa.model.Lottery
import com.example.lambda_aaa.model.LotteryRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EntrantLotteriesViewModelTest {

    private val campsiteRepo = mockk<CampsiteRepository>()
    private val lotteryRepo = mockk<LotteryRepository>()
    private val viewModel = EntrantLotteriesViewModel(
        campsiteRepo = campsiteRepo,
        lotteryRepo = lotteryRepo
    )

    // isRegistrationOpen() uses the real date, so periods are relative to now
    private val today = LocalDate.now()

    private fun period(startOffset: Long, endOffset: Long) =
        DateRange(today.plusDays(startOffset), today.plusDays(endOffset))

    private fun lottery(
        id: String,
        registration: DateRange?,
        campsiteIds: List<String> = listOf("c1")
    ) = Lottery(
        campsiteIDs = campsiteIds,
        name = id,
        registrationPeriod = registration,
        id = id,
        numWinners = 1
    )

    private fun allLotteries(vararg lotteries: Lottery) {
        every { lotteryRepo.getAllLotteries(any()) } answers {
            firstArg<(Boolean, List<Lottery>, String?) -> Unit>()
                .invoke(true, lotteries.toList(), null)
        }
    }

    private fun campsiteLookup(vararg campsites: Campsite) {
        val byId = campsites.associateBy { it.cid }
        every { campsiteRepo.getCampsite(any(), any()) } answers {
            val campsite = byId[firstArg<String>()]
            secondArg<(Boolean, Campsite?, String?) -> Unit>()
                .invoke(campsite != null, campsite, null)
        }
    }

    private fun shownIds() = viewModel.uiState.lotteries.map { it.lottery.id }

    @Test
    fun load_showsOnlyLotteriesOpenForRegistration() {
        allLotteries(
            lottery("open", period(-2, 2)),
            lottery("notYetOpen", period(1, 5)),
            lottery("closed", period(-5, -1)),
            lottery("noPeriod", null)
        )
        campsiteLookup(Campsite(cid = "c1", name = "Pine Ridge"))

        viewModel.load()

        assertEquals(listOf("open"), shownIds())
        assertFalse(viewModel.uiState.isLoading)
        assertNull(viewModel.uiState.error)
    }

    @Test
    fun load_registrationStartingToday_isShown() {
        allLotteries(lottery("startsToday", period(0, 3)))
        campsiteLookup(Campsite(cid = "c1", name = "Pine Ridge"))

        viewModel.load()

        assertEquals(listOf("startsToday"), shownIds())
    }

    @Test
    fun load_registrationEndingToday_isShown() {
        allLotteries(lottery("endsToday", period(-3, 0)))
        campsiteLookup(Campsite(cid = "c1", name = "Pine Ridge"))

        viewModel.load()

        assertEquals(listOf("endsToday"), shownIds())
    }

    @Test
    fun load_joinsCampsiteNames() {
        allLotteries(lottery("multi", period(-1, 1), listOf("c1", "c2")))
        campsiteLookup(
            Campsite(cid = "c1", name = "Pine Ridge"),
            Campsite(cid = "c2", name = "Lakeview")
        )

        viewModel.load()

        assertEquals("Pine Ridge, Lakeview", viewModel.uiState.lotteries.single().campsiteNames)
    }

    @Test
    fun load_sharedCampsite_isFetchedOnce() {
        allLotteries(
            lottery("a", period(-1, 1), listOf("c1")),
            lottery("b", period(-1, 1), listOf("c1"))
        )
        campsiteLookup(Campsite(cid = "c1", name = "Pine Ridge"))

        viewModel.load()

        verify(exactly = 1) { campsiteRepo.getCampsite("c1", any()) }
        assertEquals(2, viewModel.uiState.lotteries.size)
    }

    @Test
    fun load_campsiteFailsToLoad_lotteryStillShown() {
        allLotteries(lottery("open", period(-1, 1), listOf("missing")))
        campsiteLookup() // nothing can be found

        viewModel.load()

        assertEquals(listOf("open"), shownIds())
        assertEquals("", viewModel.uiState.lotteries.single().campsiteNames)
    }

    @Test
    fun load_noOpenLotteries_isEmpty_withoutCampsiteRequests() {
        allLotteries(lottery("closed", period(-5, -1)))
        campsiteLookup()

        viewModel.load()

        assertTrue(viewModel.uiState.lotteries.isEmpty())
        assertFalse(viewModel.uiState.isLoading)
        verify(exactly = 0) { campsiteRepo.getCampsite(any(), any()) }
    }

    @Test
    fun load_sortsByNameIgnoringCase() {
        allLotteries(
            lottery("banana", period(-1, 1)),
            lottery("Apple", period(-1, 1)),
            lottery("cherry", period(-1, 1))
        )
        campsiteLookup(Campsite(cid = "c1", name = "Pine Ridge"))

        viewModel.load()

        assertEquals(listOf("Apple", "banana", "cherry"), shownIds())
    }

    @Test
    fun load_failure_setsError() {
        every { lotteryRepo.getAllLotteries(any()) } answers {
            firstArg<(Boolean, List<Lottery>, String?) -> Unit>().invoke(false, emptyList(), "offline")
        }

        viewModel.load()

        assertEquals("offline", viewModel.uiState.error)
        assertFalse(viewModel.uiState.isLoading)
    }
}