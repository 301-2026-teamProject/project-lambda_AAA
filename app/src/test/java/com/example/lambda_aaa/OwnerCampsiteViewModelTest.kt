package com.example.lambda_aaa.viewmodel

import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.OwnerCampsitesViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The repository is replaced by a MockK fake, so these tests never touch Firestore.
 * Each stub answers by calling the callback immediately with the data we choose.
 */
class OwnerCampsitesViewModelTest {

    private val campsiteRepo = mockk<CampsiteRepository>()
    private val viewModel = OwnerCampsitesViewModel(campsiteRepo = campsiteRepo)

    private fun respondWith(
        ok: Boolean,
        campsites: List<Campsite> = emptyList(),
        message: String? = null
    ) {
        every { campsiteRepo.getOwnerCampsites(any(), any()) } answers {
            secondArg<(Boolean, List<Campsite>, String?) -> Unit>().invoke(ok, campsites, message)
        }
    }

    @Test
    fun initialState_isLoading() =
        assertTrue(viewModel.uiState.isLoading)

    @Test
    fun load_requestsCampsitesForGivenOwner() {
        respondWith(ok = true)
        viewModel.load("owner1")
        verify { campsiteRepo.getOwnerCampsites("owner1", any()) }
    }

    @Test
    fun load_success_showsCampsitesSortedByName() {
        respondWith(
            ok = true,
            campsites = listOf(
                Campsite(cid = "c1", name = "pine Ridge"),
                Campsite(cid = "c2", name = "Aspen Grove"),
                Campsite(cid = "c3", name = "lakeview")
            )
        )

        viewModel.load("owner1")

        val state = viewModel.uiState
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(listOf("Aspen Grove", "lakeview", "pine Ridge"), state.campsites.map { it.name })
    }

    @Test
    fun load_noCampsites_isEmptyWithoutError() {
        respondWith(ok = true, campsites = emptyList())

        viewModel.load("owner1")

        assertFalse(viewModel.uiState.isLoading)
        assertTrue(viewModel.uiState.campsites.isEmpty())
        assertNull(viewModel.uiState.error)
    }

    @Test
    fun load_failure_setsErrorMessage() {
        respondWith(ok = false, message = "PERMISSION_DENIED")

        viewModel.load("owner1")

        assertFalse(viewModel.uiState.isLoading)
        assertEquals("PERMISSION_DENIED", viewModel.uiState.error)
    }

    @Test
    fun load_failureWithoutMessage_usesDefaultError() {
        respondWith(ok = false, message = null)
        viewModel.load("owner1")
        assertEquals("Couldn't load campsites", viewModel.uiState.error)
    }

    @Test
    fun load_retryAfterFailure_clearsError() {
        respondWith(ok = false, message = "offline")
        viewModel.load("owner1")

        respondWith(ok = true, campsites = listOf(Campsite(cid = "c1", name = "Pine Ridge")))
        viewModel.load("owner1")

        assertNull(viewModel.uiState.error)
        assertEquals(1, viewModel.uiState.campsites.size)
    }
}