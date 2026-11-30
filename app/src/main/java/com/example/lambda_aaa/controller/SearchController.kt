package com.example.lambda_aaa.controller

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.lambda_aaa.model.Campsite
import com.example.lambda_aaa.model.CampsiteRepository
import com.example.lambda_aaa.model.UserProfile
import com.example.lambda_aaa.model.UserRepository
import java.time.LocalDate

class SearchController(
    private val campsiteRepository: CampsiteRepository,
    private val userRepository: UserRepository
    //private val lotteryRepository: LotteryRepository
) {
    var campsites by mutableStateOf(listOf<Campsite>())
    var filteredCampsites by mutableStateOf(listOf<Campsite>())
    //var lotteries by mutableStateOf(listOf<Lottery>())
    var profiles by mutableStateOf(listOf<UserProfile>())
    var filteredProfiles by mutableStateOf(listOf<UserProfile>())
    var images by mutableStateOf(listOf<String>())
    var filteredImages by mutableStateOf(listOf<String>())
    var isLoading by mutableStateOf(true)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    init { refresh() }

    /**
     * Refreshes the used repositories (pulls them from the database again).
     *
     * @return nothing
     */
    fun refresh() {

        Log.d("agh", "Refreshed!")
        images = emptyList()
        filteredImages = images

        fetchCampsites()
        filteredCampsites = campsites

        fetchProfiles()
        filteredProfiles = profiles
    }

    /**
     * Collects all the campsites from its repository and stores it in a local variable.
     *
     * @return nothing
     */
    fun fetchCampsites() {
        /* also get lottery of this campsite */
        campsiteRepository.refresh()
        campsiteRepository.getAllCampsites { success, campsites, msg ->
            if (success) {
                this.campsites = campsites
                this.images += campsiteRepository.getImages()
            } else {
                errorMessage = "Failed to load campsites: $msg"
            }
            isLoading = false
        }
    }

    /**
     * Prints the number of stored campsites.
     *
     * @return nothing
     */
    fun fetchCampsiteNum(): Int {
        return campsites.size
    }

    /**
     * Collects all the profiles from its repository and stores it in a local variable.
     *
     * @return nothing
     */
    fun fetchProfiles() {
        userRepository.refresh()
        userRepository.getAllProfiles { success, profiles, msg ->
            if (success) {
                this.profiles = profiles
                this.images += userRepository.getImages()
            } else {
                errorMessage = "Failed to load profiles: $msg"
            }
            isLoading = false
        }
    }

    /**
     * Prints the number of stored profiles.
     *
     * @return nothing
     */
    fun fetchProfileNum(): Int {
        return profiles.size
    }

    /**
     * Prints the number of stored profiles that are banned.
     *
     * @return nothing
     */
    fun fetchBanProfileNum(): Int {
        val bannedProfiles = profiles.filter { profile ->
            val banFilter = (profile.banCheck != null)
            banFilter
        }
        return bannedProfiles.size
    }

    /**
     * Prints the number of stored images.
     *
     * @return nothing
     */
    fun fetchImageNum(): Int {
        return images.size
    }

    /**
     * Filters the campsites shown based on various criteria.
     *
     * @param searchQuery filters the campsites based on if the query matches the campsite name.
     * @param selectedLocation filters the campsites based on if the query matches the campsite location.
     * @param selectedGuestCount filters the campsites based on if the query matches the campsite guest count.
     * @param startDate filters the campsites based on if the query matches the campsite start date.
     * @param endDate filters the campsites based on if the query matches the campsite end date.
     *
     * @return nothing
     */
    fun filterCampsite(
        searchQuery: String = "",
        selectedLocation: String?,
        selectedGuestCount: Int?,
        startDate: LocalDate?,
        endDate: LocalDate?
    ) {
        filteredCampsites = campsites.filter { campsite ->
            val matchSearch = (searchQuery == "" || campsite.name.lowercase().contains(searchQuery.lowercase())) // Checks if the searchbar is empty, or if a campsite has part of its text
            val matchesLocation = (selectedLocation == null || campsite.address == selectedLocation) // Checks if a campsite location matches the searched one
            val matchesGuests = (selectedGuestCount == null || selectedGuestCount <= campsite.maxOccupancy) // Checks if an inputted occupancy count is less than the campsite one
            val matchesDates = (startDate == null || endDate == null ||
                (!campsite.availablePeriod.start.isAfter(startDate) && !campsite.availablePeriod.end.isBefore(endDate)))
            matchSearch && matchesLocation && matchesGuests && matchesDates
        }
    }

    /**
     * Filters the profiles shown based on various criteria.
     *
     * @param searchQuery filters the profiles based on if the query matches the profiles name.
     * @param banCheck filters the profiles based on their ban status.
     *
     * @return nothing
     */
    fun filterProfiles(
        searchQuery: String = "",
        banCheck: Boolean = false
    ) {
        filteredProfiles = profiles.filter { profile ->
            val matchSearch = (searchQuery == "" || profile.name.lowercase().contains(searchQuery.lowercase())) // Checks if the searchbar is empty, or if a profile has part of its text
            val banFilter = (profile.banCheck == null)
            matchSearch && (!banFilter || !banCheck)

        }
    }

    /**
     * Filters the images shown based on various criteria.
     *
     * @param searchQuery filters the profiles based on if the query is inside the image URL.
     *
     * @return nothing
     */
    fun filterImages(
        searchQuery: String = "",
    ) {
        filteredImages = images.filter { image ->
            val matchSearch = (searchQuery == "" || image.lowercase().contains(searchQuery.lowercase())) // Checks if the searchbar is empty, or if a profile has part of its text
            matchSearch
        }
    }
}
