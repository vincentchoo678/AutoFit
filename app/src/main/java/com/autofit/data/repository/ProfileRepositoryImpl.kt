package com.autofit.data.repository

import com.autofit.data.local.dao.UserProfileDao
import com.autofit.data.mapper.toDomain
import com.autofit.data.mapper.toEntity
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProfileRepositoryImpl(private val userProfileDao: UserProfileDao) : ProfileRepository {
    override fun observeProfile(): Flow<UserProfile?> = userProfileDao.observe().map { it?.toDomain() }
    override suspend fun saveProfile(profile: UserProfile) = userProfileDao.upsert(profile.toEntity())
}
