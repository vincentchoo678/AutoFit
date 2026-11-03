# Task: real user profile (setup screen, persistence, drives generation and overload)

Goal: replace PLACEHOLDER_USER_PROFILE with a real profile the user sets on first launch and can edit later.
The profile must (a) be stored in Room, (b) constrain which exercises the AI may use (equipment),
(c) supply experienceLevel to the progressive-overload math, (d) be passed to routine generation.

## Ground rules
- Follow CLAUDE.md. Smallest change that does the job; no unrelated refactors.
- Paths are LOGICAL package locations under `com.autofit`. Find existing files by name; match each file's own `package` line.
- Existing earlier edits stay: RoutinePayloadBuilder (takes MasterExerciseRepository, sends allowedExercises),
  ClaudeAiClient timeouts, RoutineRepository/saved routine layer. Do NOT revert them.
- Do NOT change model strings in ClaudeAiClient.kt. Do NOT read local.properties.
- No destructive migration. Explicit Migration(2, 3) only.
- Domain stays pure Kotlin. Data enums/strings are converted with exhaustive `when` mappers, never `valueOf(name)`.
- The existing domain `UserProfile` and `ExperienceLevel` stay as they are. Do not redefine them.

## Verify (report real output; do not claim success without running)
1. `.\gradlew.bat assembleDebug --console=plain` : show ONLY lines starting with `e:`, containing `FAILED`, or the final BUILD line.
2. `.\gradlew.bat testDebugUnitTest --console=plain` : same filter.
3. After the build, open the exported `app/schemas/.../3.json` and confirm the `user_profile` createSql matches MIGRATION_2_3's resulting columns (names, types, NOT NULL, primary key). If it differs, adjust the migration to match the exported schema.
4. Do not commit. List every file you created or changed.
If Room reports a schema/migration mismatch, stop and show the exact message.

## Part A: data layer

### domain/model/EquipmentPreset.kt (package com.autofit.domain.model)
```kotlin
package com.autofit.domain.model

/**
 * The equipment choices offered on the profile screen. Strings must match
 * MasterExercise.equipmentType values in the seeded library exactly (case-insensitive compare is
 * used where they are matched). "Bands" is intentionally absent: the library has no band exercises yet.
 */
enum class EquipmentPreset(val label: String, val equipment: List<String>) {
    FULL_GYM("Full gym", listOf("Barbell", "Dumbbell", "Cable", "Machine", "Bodyweight")),
    DUMBBELLS_ONLY("Dumbbells only", listOf("Dumbbell", "Bodyweight")),
    BODYWEIGHT("Bodyweight", listOf("Bodyweight"));

    companion object {
        /** Reverse lookup for pre-filling the edit screen; falls back to FULL_GYM for unknown lists. */
        fun fromEquipment(equipment: List<String>): EquipmentPreset {
            val wanted = equipment.map { it.lowercase() }.toSet()
            return entries.firstOrNull { p -> p.equipment.map { it.lowercase() }.toSet() == wanted } ?: FULL_GYM
        }
    }
}
```

### domain/repository/ProfileRepository.kt
```kotlin
package com.autofit.domain.repository

import com.autofit.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    /** Emits null when no profile has been saved yet. */
    fun observeProfile(): Flow<UserProfile?>
    suspend fun saveProfile(profile: UserProfile)
}
```

### data/local/entity/UserProfileEntity.kt
Single-row table: the primary key is always 1 so saving replaces the row.
```kotlin
package com.autofit.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    val experienceLevel: String,
    val primaryGoal: String,
    val daysPerWeek: Int,
    /** Comma-separated equipment types, e.g. "Dumbbell,Bodyweight". */
    val equipmentAccess: String
) {
    companion object { const val SINGLE_ROW_ID = 1 }
}
```

### data/local/dao/UserProfileDao.kt
```kotlin
package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.autofit.data.local.entity.UserProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun observe(): Flow<UserProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)
}
```

### data/mapper/ProfileMappers.kt
Exhaustive `when` in the domain-to-data direction. In the data-to-domain direction, unknown stored text falls back to a safe default (so a bad row can never crash the app). Use the real enum entries from the existing enums; if ExperienceLevel or TrainingGoal have more values than shown here, the compiler will tell you, so cover them all.
```kotlin
package com.autofit.data.mapper

import com.autofit.data.local.entity.UserProfileEntity
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.UserProfile

fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    experienceLevel = when (experienceLevel) {
        ExperienceLevel.BEGINNER -> "BEGINNER"
        ExperienceLevel.INTERMEDIATE -> "INTERMEDIATE"
    },
    primaryGoal = when (primaryGoal) {
        TrainingGoal.HYPERTROPHY -> "HYPERTROPHY"
        TrainingGoal.STRENGTH -> "STRENGTH"
        TrainingGoal.GENERAL_FITNESS -> "GENERAL_FITNESS"
    },
    daysPerWeek = daysPerWeek,
    equipmentAccess = equipmentAccess.joinToString(",")
)

fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    experienceLevel = when (experienceLevel) {
        "INTERMEDIATE" -> ExperienceLevel.INTERMEDIATE
        else -> ExperienceLevel.BEGINNER
    },
    primaryGoal = when (primaryGoal) {
        "STRENGTH" -> TrainingGoal.STRENGTH
        "GENERAL_FITNESS" -> TrainingGoal.GENERAL_FITNESS
        else -> TrainingGoal.HYPERTROPHY
    },
    daysPerWeek = daysPerWeek,
    equipmentAccess = equipmentAccess.split(",").map { it.trim() }.filter { it.isNotEmpty() }
)
```

### data/repository/ProfileRepositoryImpl.kt
```kotlin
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
```

### data/local/AppDatabase.kt
- Add `UserProfileEntity::class` to entities; change `version = 2` to `version = 3`.
- Add `abstract fun userProfileDao(): UserProfileDao`.
- Add `MIGRATION_2_3` creating `user_profile` (columns: id INTEGER NOT NULL primary key, experienceLevel TEXT NOT NULL,
  primaryGoal TEXT NOT NULL, daysPerWeek INTEGER NOT NULL, equipmentAccess TEXT NOT NULL). Mirror the style of
  MIGRATION_1_2 and verify against 3.json (see Verify step 3).
- `.addMigrations(MIGRATION_1_2, MIGRATION_2_3)`.

### AutoFitApplication.kt
Add `val profileRepository: ProfileRepository by lazy { ProfileRepositoryImpl(userProfileDao = database.userProfileDao()) }`.

### data/ai/RoutinePayloadBuilder.kt  (equipment must constrain the AI)
Change the allowed list so only exercises the user can actually perform are sent:
```kotlin
val equipment = profile.equipmentAccess.map { it.lowercase() }.toSet()
val allowed = masterExerciseRepository.getAll()
    .filter { it.equipmentType.lowercase() in equipment }
    .map { it.name }
```
The master-list guardrail in the validator still checks against the FULL library (that is correct and unchanged).

## Part B: UI and navigation
Use plain Material 3 for now (a restyle to the mockups comes later). Strings from the mockup: title "Set up your profile",
subtitle "Shapes every routine AutoFit builds for you.", sections "Experience level" (Beginner / Intermediate),
"Primary goal" (Hypertrophy / Strength / General fitness), "Training days per week" (stepper, 2 to 6, shows
"N days a week"), "Equipment access" (the three EquipmentPreset labels, single choice), button "Save profile",
footnote "You can change this anytime".

1. `presentation/profile/ProfileViewModel.kt` + `ProfileSetupScreen.kt`. StateFlow-based like the other screens.
   The ViewModel loads the current profile once to pre-fill; `isEditing = a profile already existed`.
   Defaults for a brand-new user: BEGINNER, HYPERTROPHY, 4 days, FULL_GYM.
   Equipment selection maps to `EquipmentPreset.equipment` when building the UserProfile.
   Save calls `ProfileRepository.saveProfile` and then signals completion (StateFlow flag consumed once, same pattern as RoutineViewModel's plannedExercisesForWorkout).
2. `AutoFitNavHost.kt`:
   - Delete PLACEHOLDER_USER_PROFILE. Observe `application.profileRepository.observeProfile()`; distinguish "not loaded yet"
     from "no profile" (e.g. a small sealed type) so there is no flash of the wrong screen.
   - New route PROFILE. Start destination is a lightweight gate: while loading show a spinner; if no profile go to PROFILE
     (back-stack cleared so system back exits the app); otherwise go to READINESS.
   - Pass the REAL profile to RoutineSelectionScreen (`userProfile`) and use `profile.experienceLevel` where the
     placeholder's was used for PendingWorkout / WorkoutViewModel.
   - Add a "Profile" TextButton on the Readiness destination that opens PROFILE (edit mode, back allowed).
   - After saving: first-run goes to READINESS with the setup screen removed from the back stack; edit mode pops back.
3. Stale routine prompt: a saved routine may have been generated for an older profile (today every existing routine was
   made for the placeholder). When a profile is saved AND (there was no previous profile OR it differs from the previous one)
   AND a saved routine exists (`RoutineRepository.observeActiveRoutine().first() != null`), show an AlertDialog:
   "Your saved routine was built for a different profile. Regenerate it now? This uses one AI request."
   Buttons "Regenerate now" / "Keep current routine".
   "Regenerate now" navigates to ROUTINE_SELECTION and triggers generation once (use an optional boolean nav argument
   such as `autoRegenerate`, consumed once, with the existing double-tap guard in RoutineViewModel.generateRoutine).
   "Keep" just continues. Do this part LAST, after the rest builds.

## Part C: tests (pure JVM, no Android)
`EquipmentPresetTest`: fromEquipment round-trips each preset (also with different case and order), and an unknown
list falls back to FULL_GYM. `ProfileMappersTest`: UserProfile -> entity -> UserProfile round trip for all
ExperienceLevel x TrainingGoal values, plus an unknown stored string falling back to the defaults.
Do not delete or weaken existing tests.
