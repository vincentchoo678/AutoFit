package com.autofit.domain.repository

import com.autofit.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    /** Emits null when no profile has been saved yet. */
    fun observeProfile(): Flow<UserProfile?>
    suspend fun saveProfile(profile: UserProfile)
}
