package com.autofit.presentation.importing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.domain.importing.ImportBatchInfo
import com.autofit.domain.importing.ImportOptions
import com.autofit.domain.importing.ImportPlan
import com.autofit.domain.importing.ImportRepository
import com.autofit.domain.importing.InferredExercise
import com.autofit.domain.importing.NameMatch
import com.autofit.domain.importing.Resolution
import com.autofit.domain.importing.StrongParseResult
import com.autofit.domain.importing.WeightUnit
import com.autofit.domain.importing.buildImportPlan
import com.autofit.domain.importing.inferNewExercise
import com.autofit.domain.importing.matchStrongName
import com.autofit.domain.importing.parseStrongCsv
import com.autofit.domain.importing.resolveImport
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.repository.MasterExerciseRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.UUID

/** What the user decided for one unmatched Strong name. */
sealed interface ExerciseDecision {
    data class MatchTo(val exerciseId: Long, val exerciseName: String) : ExerciseDecision
    data class CreateCustom(val draft: CustomDraft) : ExerciseDecision
    data object Skip : ExerciseDecision
}

/** The editable fields of a custom exercise the import would create. */
data class CustomDraft(val muscleGroup: String, val equipment: Set<Equipment>, val isCompound: Boolean, val isCardio: Boolean) {
    companion object {
        fun from(inferred: InferredExercise) =
            CustomDraft(inferred.muscleGroup, inferred.equipment, inferred.isCompound, inferred.isCardio)
    }
}

data class ReviewItem(
    val key: String,
    val name: String,
    val setCount: Int,
    val inferred: CustomDraft,
    val assisted: Boolean
)

data class ImportPreview(
    val workouts: Int,
    val firstStartMillis: Long?,
    val lastStartMillis: Long?,
    val sets: Int,
    val warmupsSkipped: Int,
    val dropsSkipped: Int,
    val cardioRows: Int,
    val duplicates: Int,
    val invalidRows: Int,
    val exercisesMatched: Int,
    val exercisesToReview: Int
)

data class ImportResult(val importedWorkouts: Int, val duplicates: Int, val sets: Int, val cardioLogs: Int, val timedSkipped: Int, val skippedByChoice: Int)

enum class ImportStage { PICK, PARSING, PREVIEW, IMPORTING, DONE }

data class ImportUiState(
    val stage: ImportStage = ImportStage.PICK,
    val fileName: String? = null,
    val errorMessage: String? = null,
    val options: ImportOptions = ImportOptions(),
    val preview: ImportPreview? = null,
    val review: List<ReviewItem> = emptyList(),
    val decisions: Map<String, ExerciseDecision> = emptyMap(),
    /** Library and custom exercises, for the "Match to..." picker. */
    val library: List<MasterExercise> = emptyList(),
    /** 0..1 while importing. */
    val progress: Float = 0f,
    val result: ImportResult? = null,
    val batches: List<ImportBatchInfo> = emptyList(),
    val confirmRemove: ImportBatchInfo? = null,
    /** After "Remove imported data": how many workouts went. */
    val removedMessage: String? = null
) {
    /** "Apply" is enabled when every name that needs a decision has one. */
    val canApply: Boolean get() = stage == ImportStage.PREVIEW && preview != null && review.all { it.key in decisions }

    /** Names the bulk buttons would still apply to. */
    val undecidedCount: Int get() = review.count { it.key !in decisions }
}

/**
 * Local only: reads a Strong CSV, previews it, then writes completed workouts. Nothing here talks to the AI, and
 * nothing is saved until the user taps Apply.
 */
class ImportViewModel(
    private val importRepository: ImportRepository,
    private val library: MasterExerciseRepository,
    private val customExercises: CustomExerciseManager,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    private val newBatchId: () -> String = { UUID.randomUUID().toString() }
) : ViewModel() {

    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    private var parsed: StrongParseResult.Success? = null
    private var plan: ImportPlan? = null
    private var matches: Map<String, NameMatch> = emptyMap() // by canonical key
    private var existingSeconds: Set<Long> = emptySet()

    init {
        refreshBatches()
    }

    // ------------------------------------------------------------------ choose + preview

    /** The screen read the file; [text] is its content. Nothing is saved. */
    fun onFileText(text: String, fileName: String?) {
        _state.update { it.copy(stage = ImportStage.PARSING, fileName = fileName, errorMessage = null, result = null, removedMessage = null) }
        viewModelScope.launch {
            val result = withContext(compute) { parseStrongCsv(text) }
            when (result) {
                is StrongParseResult.NotStrong -> _state.update { it.copy(stage = ImportStage.PICK, errorMessage = result.reason) }
                is StrongParseResult.Success -> {
                    parsed = result
                    replan(resetDecisions = true)
                }
            }
        }
    }

    fun onFileUnreadable() {
        _state.update { it.copy(stage = ImportStage.PICK, errorMessage = "That file could not be read.") }
    }

    fun onUnit(unit: WeightUnit) = changeOptions { it.copy(unit = unit) }

    fun onUseFileNames(use: Boolean) = changeOptions { it.copy(useFileNames = use) }

    fun onIncludeDrops(include: Boolean) = changeOptions { it.copy(includeDrops = include) }

    private fun changeOptions(change: (ImportOptions) -> ImportOptions) {
        _state.update { it.copy(options = change(it.options)) }
        if (parsed != null && _state.value.stage == ImportStage.PREVIEW) viewModelScope.launch { replan(resetDecisions = false) }
    }

    private suspend fun replan(resetDecisions: Boolean) {
        val file = parsed ?: return
        val options = _state.value.options
        val newPlan = withContext(compute) { buildImportPlan(file.rows, file.invalidRows, options, zone) }
        plan = newPlan
        val libraryList = library.getAll()
        existingSeconds = importRepository.existingStartSeconds()
        val names = libraryList.map { it.name }
        matches = withContext(compute) {
            newPlan.exerciseUses.associate { use ->
                val m = matchStrongName(use.displayName, names)
                // The cardio-only hint is known here (from the rows), so the inferred draft can use it.
                use.key to if (m is NameMatch.Unmatched) NameMatch.Unmatched(inferNewExercise(use.displayName, use.allCardioShaped), m.assisted) else m
            }
        }
        val review = newPlan.exerciseUses.mapNotNull { use ->
            (matches[use.key] as? NameMatch.Unmatched)?.let { ReviewItem(use.key, use.displayName, use.setCount, CustomDraft.from(it.inferred), it.assisted) }
        }
        val duplicates = newPlan.workouts.count { it.startMillis / 1000 in existingSeconds }
        val cardioRows = newPlan.workouts.sumOf { w -> w.sets.count { it.cardioShaped } }
        val preview = ImportPreview(
            workouts = newPlan.workouts.size,
            firstStartMillis = newPlan.firstStartMillis,
            lastStartMillis = newPlan.lastStartMillis,
            sets = newPlan.workouts.sumOf { w -> w.sets.count { !it.cardioShaped } },
            warmupsSkipped = newPlan.skipped.warmups,
            dropsSkipped = newPlan.skipped.drops,
            cardioRows = cardioRows,
            duplicates = duplicates,
            invalidRows = newPlan.skipped.invalid,
            exercisesMatched = newPlan.exerciseUses.size - review.size,
            exercisesToReview = review.size
        )
        _state.update { st ->
            val keep = if (resetDecisions) emptyMap() else st.decisions.filterKeys { k -> review.any { it.key == k } }
            // "Assisted" never merges into the unassisted exercise: it starts as "Create as custom".
            val defaults = review.filter { it.assisted && it.key !in keep }.associate { it.key to ExerciseDecision.CreateCustom(it.inferred) }
            st.copy(
                stage = ImportStage.PREVIEW, preview = preview, review = review, library = libraryList.sortedBy { it.name.lowercase() },
                decisions = keep + defaults, errorMessage = null
            )
        }
    }

    // ------------------------------------------------------------------ review

    fun onDecision(key: String, decision: ExerciseDecision) = _state.update { it.copy(decisions = it.decisions + (key to decision)) }

    fun onClearDecision(key: String) = _state.update { it.copy(decisions = it.decisions - key) }

    /** Bulk: only names WITHOUT a decision, so an explicit "Match to..." survives and a second press is a no-op. */
    fun onCreateAllCustom() = bulkDecide { ExerciseDecision.CreateCustom(it.inferred) }

    fun onSkipAll() = bulkDecide { ExerciseDecision.Skip }

    private fun bulkDecide(decide: (ReviewItem) -> ExerciseDecision) = _state.update { st ->
        val added = st.review.filter { it.key !in st.decisions }.associate { it.key to decide(it) }
        if (added.isEmpty()) st else st.copy(decisions = st.decisions + added)
    }

    // ------------------------------------------------------------------ import

    /** Custom exercises first (local only), then the workouts in batches, one transaction each. */
    fun onApply() {
        val current = _state.value
        val thePlan = plan ?: return
        if (!current.canApply) return
        _state.update { it.copy(stage = ImportStage.IMPORTING, progress = 0f, errorMessage = null) }
        viewModelScope.launch {
            val libraryList = library.getAll()
            val byName = libraryList.associateBy { it.name.lowercase() }
            val resolutions = mutableMapOf<String, Resolution>()
            val toCreate = mutableListOf<Pair<String, CustomDraft>>() // key to draft
            thePlan.exerciseUses.forEach { use ->
                val match = matches[use.key]
                if (match is NameMatch.Matched) {
                    byName[match.libraryName.lowercase()]?.let { resolutions[use.key] = Resolution.Target(it.id, it.isCardio) }
                } else when (val d = current.decisions[use.key]) {
                    is ExerciseDecision.MatchTo -> libraryList.firstOrNull { it.id == d.exerciseId }
                        ?.let { resolutions[use.key] = Resolution.Target(it.id, it.isCardio) }
                    is ExerciseDecision.CreateCustom -> toCreate += use.key to d.draft
                    else -> resolutions[use.key] = Resolution.Skip
                }
            }

            // Nothing new to import (everything is a duplicate): do not create anything.
            val placeholders = resolutions + toCreate.mapIndexed { i, (key, draft) -> key to Resolution.Target(-1L - i, draft.isCardio) }
            if (resolveImport(thePlan, placeholders, existingSeconds).workouts.isEmpty()) {
                finishWith(resolveImport(thePlan, placeholders, existingSeconds).counts)
                return@launch
            }

            val batchId = newBatchId()
            val createdIds = mutableListOf<Long>()
            for ((key, draft) in toCreate) {
                val use = thePlan.exerciseUses.first { it.key == key }
                val name = use.displayName.take(AutoFitConstants.CUSTOM_NAME_MAX).trim()
                val result = customExercises.create(
                    name, draft.muscleGroup, draft.equipment, draft.isCompound && !draft.isCardio,
                    if (draft.isCardio) TrackingType.CARDIO else TrackingType.STRENGTH
                )
                when (result) {
                    is CustomExerciseResult.Saved -> {
                        createdIds += result.exercise.id
                        resolutions[key] = Resolution.Target(result.exercise.id, result.exercise.isCardio)
                    }
                    is CustomExerciseResult.Invalid -> {
                        // Nothing has been imported yet: undo the custom exercises made so far and stop.
                        createdIds.forEach { id -> libraryList.firstOrNull { it.id == id }?.let { customExercises.delete(it) } }
                        _state.update { it.copy(stage = ImportStage.PREVIEW, errorMessage = "Could not create \"$name\": ${result.message}") }
                        return@launch
                    }
                    else -> Unit
                }
            }

            val insertion = resolveImport(thePlan, resolutions, existingSeconds)
            val chunks = insertion.workouts.chunked(AutoFitConstants.IMPORT_BATCH_SIZE)
            chunks.forEachIndexed { i, chunk ->
                importRepository.insertBatch(batchId, chunk)
                _state.update { it.copy(progress = (i + 1f) / chunks.size) }
            }
            importRepository.recordCreatedExercises(batchId, createdIds)
            finishWith(insertion.counts)
        }
    }

    private suspend fun finishWith(counts: com.autofit.domain.importing.ImportCounts) {
        val batches = importRepository.batches()
        _state.update {
            it.copy(
                stage = ImportStage.DONE, progress = 1f, batches = batches,
                result = ImportResult(counts.workouts, counts.duplicates, counts.sets, counts.cardioLogs, counts.timedSkipped, counts.skippedByChoice)
            )
        }
    }

    /** Back to the first step (the next file, or the same one again). */
    fun onStartOver() {
        parsed = null
        plan = null
        _state.update { it.copy(stage = ImportStage.PICK, preview = null, review = emptyList(), decisions = emptyMap(), result = null, fileName = null, errorMessage = null) }
    }

    // ------------------------------------------------------------------ remove

    fun refreshBatches() {
        viewModelScope.launch { _state.update { it.copy(batches = importRepository.batches()) } }
    }

    fun onRemoveRequested(batch: ImportBatchInfo) = _state.update { it.copy(confirmRemove = batch) }

    fun onRemoveDismissed() = _state.update { it.copy(confirmRemove = null) }

    /** Deletes the batch's workouts (sets cascade); AutoFit workouts are untouched. Unused custom exercises it created go too. */
    fun onRemoveConfirmed() {
        val batch = _state.value.confirmRemove ?: return
        _state.update { it.copy(confirmRemove = null) }
        viewModelScope.launch {
            val removed = importRepository.removeBatch(batch.batchId)
            for (id in importRepository.createdExercises(batch.batchId)) {
                // CustomExerciseManager.delete refuses an exercise that is still used (history or routines).
                library.getById(id)?.let { customExercises.delete(it) }
            }
            importRepository.forgetCreatedExercises(batch.batchId)
            _state.update { it.copy(batches = emptyList(), removedMessage = "Removed $removed imported workouts.") }
            refreshBatches()
        }
    }

    class Factory(
        private val importRepository: ImportRepository,
        private val library: MasterExerciseRepository,
        private val customExercises: CustomExerciseManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ImportViewModel(importRepository, library, customExercises) as T
    }
}
