package com.autofit.presentation.today

import com.autofit.presentation.common.ui.TintCard
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import android.content.res.Configuration
import com.autofit.presentation.common.LocalSimplifiedMode
import com.autofit.presentation.common.format.plural
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.data.healthconnect.HealthConnectManager
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.dashboard.DayFlag
import com.autofit.domain.dashboard.Insight
import com.autofit.domain.dashboard.RecentPr
import com.autofit.domain.dashboard.WeekProgress
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.WeekCount
import com.autofit.domain.measurements.MeasurementTrend
import com.autofit.domain.measurements.MeasurementType
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.routine.formatRelativeDay
import com.autofit.presentation.common.flagColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.CardShape
import com.autofit.presentation.common.ui.FlagCard
import com.autofit.presentation.common.ui.InkCard
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.StepperButton
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.common.ui.charts.BarChart
import com.autofit.presentation.common.ui.charts.Sparkline
import com.autofit.presentation.history.formatSetText
import com.autofit.presentation.measurements.LogMeasurementSheet
import com.autofit.presentation.readiness.prescriptionHeadline
import com.autofit.presentation.readiness.stateHeadline
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.PlannedExercise
import com.autofit.domain.workout.UnfinishedStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val OverlineFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onOpenReadiness: () -> Unit,
    onStartWorkout: (StartPayload) -> Unit,
    onStartEmptyWorkout: () -> Unit,
    onChooseAnotherDay: () -> Unit,
    onOpenMeasurements: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var logType by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    // One-shot navigation into the workout, same pattern as the Routine screen.
    LaunchedEffect(state.startPayload) {
        val payload = state.startPayload
        if (payload != null) {
            onStartWorkout(payload)
            viewModel.onStartHandled()
        }
    }

    // The permission dialog only ever fires from this explicit tap (lazy Health Connect permission).
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = HealthConnectManager.createPermissionRequestContract()
    ) { _ -> viewModel.refresh() }

    logType?.let { name ->
        val type = MeasurementType.entries.firstOrNull { it.name == name }
        if (type != null) {
            LogMeasurementSheet(
                type = type,
                latest = if (type == MeasurementType.WEIGHT) state.weight.latest else null,
                onSave = {
                    viewModel.logMeasurement(type, it)
                    logType = null
                },
                onDismiss = { logType = null }
            )
        }
    }

    if (confirmDiscard) {
        val sets = (state.unfinished as? UnfinishedStatus.Recent)?.workout?.setCount
            ?: (state.unfinished as? UnfinishedStatus.Stale)?.workout?.setCount ?: 0
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Discard this workout?") },
            text = { Text("${setsLoggedText(sets)} will be deleted.") },
            confirmButton = {
                TextAction("Discard", color = AutoFitTheme.colors.Fatigued, onClick = {
                    confirmDiscard = false
                    viewModel.discardUnfinished()
                })
            },
            dismissButton = { TextAction("Keep", onClick = { confirmDiscard = false }) }
        )
    }

    TodayContent(
        state = state,
        zone = ZoneId.systemDefault(),
        onResume = viewModel::resumeWorkout,
        onDiscardUnfinished = { confirmDiscard = true },
        onSaveUnfinished = viewModel::saveUnfinishedWorkout,
        onSaveProfileAnswers = viewModel::saveMissingProfile,
        onOpenReadiness = onOpenReadiness,
        onConnectHeartRate = { permissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS) },
        onStartWorkout = viewModel::startWorkout,
        onChooseAnotherDay = onChooseAnotherDay,
        onStartEmptyWorkout = onStartEmptyWorkout,
        onOpenMeasurements = onOpenMeasurements,
        onLogWeight = { logType = MeasurementType.WEIGHT.name },
        onOpenExercise = onOpenExercise,
        onCheckIn = viewModel::onCheckIn,
        modifier = modifier
    )
}

/** Stateless dashboard. Every section copes with empty data (fresh install): no NaN, no crash. */
@Composable
fun TodayContent(
    state: TodayUiState,
    zone: ZoneId,
    onOpenReadiness: () -> Unit,
    onConnectHeartRate: () -> Unit,
    onStartWorkout: () -> Unit,
    onChooseAnotherDay: () -> Unit,
    onStartEmptyWorkout: () -> Unit,
    onOpenMeasurements: () -> Unit,
    onLogWeight: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onResume: () -> Unit = {},
    onDiscardUnfinished: () -> Unit = {},
    onSaveUnfinished: () -> Unit = {},
    onSaveProfileAnswers: (Int?, com.autofit.domain.model.DailyActivity?) -> Unit = { _, _ -> },
    onCheckIn: (com.autofit.domain.model.CheckIn) -> Unit = {}
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        com.autofit.presentation.common.DemoBanner()
        ScreenHeader(title = "Today", overline = state.today.format(OverlineFormat))

        if (state.isLoading) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
            }
            return@Column
        }

        UnfinishedSection(state, zone, onResume, onDiscardUnfinished, onSaveUnfinished)
        if (state.profileNeedsInfo) ProfileQuestionCard(state.missingAge, state.missingActivity, onSaveProfileAnswers)
        ReadinessSection(state, onOpenReadiness, onConnectHeartRate, onCheckIn)
        UpNextSection(state, onStartWorkout, onChooseAnotherDay)
        TextAction("Start an empty workout", onClick = onStartEmptyWorkout, modifier = Modifier.testTag(TestTags.TODAY_START_EMPTY), showChevron = true)
        state.errorMessage?.let { Text(it, color = AutoFitTheme.colors.Fatigued, style = MaterialTheme.typography.bodySmall) }
        state.week?.let { WeekSection(it, state.streakWeeks, state.cardioDoneMin, state.cardioPlannedMin) }
        InsightsSection(state.insights)
        WeeklyBarsSection(state)
        BodySection(state, onOpenMeasurements, onLogWeight)
        RecentPrsSection(state.recentPrs, state.nowMillis, zone, onOpenExercise)
    }
}

/** Above readiness: an interrupted workout can be resumed (recent) or saved/discarded (older than 12 h). */
@Composable
private fun UnfinishedSection(
    state: TodayUiState,
    zone: ZoneId,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
    onSave: () -> Unit
) {
    when (val u = state.unfinished) {
        UnfinishedStatus.None -> Unit

        is UnfinishedStatus.Recent -> InkCard {
            val started = LocalDateTime.ofInstant(Instant.ofEpochMilli(u.workout.startedAtMillis), zone)
            Text("Workout in progress", style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp), color = AutoFitTheme.colors.OnInkCard)
            Text(
                inProgressSubtitle(u.workout.dayName, started, u.workout.setCount),
                style = MaterialTheme.typography.bodyMedium,
                color = AutoFitTheme.colors.OnInkCardSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
            )
            Button(
                onClick = onResume,
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AutoFitTheme.colors.OnInkCard, contentColor = AutoFitTheme.colors.InkCard),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) { Text("Resume", style = MaterialTheme.typography.labelLarge) }
            TextAction("Discard", color = AutoFitTheme.colors.OnInkCard, onClick = onDiscard)
        }

        is UnfinishedStatus.Stale -> AppCard {
            val started = LocalDateTime.ofInstant(Instant.ofEpochMilli(u.workout.startedAtMillis), zone)
            Text(staleTitle(started), style = MaterialTheme.typography.titleMedium)
            Text(setsLoggedText(u.workout.setCount), style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextAction("Save it", onClick = onSave)
                TextAction("Discard", color = AutoFitTheme.colors.Fatigued, onClick = onDiscard)
            }
        }
    }
}

@Composable
private fun ReadinessSection(state: TodayUiState, onOpen: () -> Unit, onConnect: () -> Unit, onCheckIn: (com.autofit.domain.model.CheckIn) -> Unit) {
    val a = state.assessment
    if (a == null) {
        AppCard { Text("Checking readiness...", style = MaterialTheme.typography.bodyMedium) }
        return
    }
    val hold = LocalSimplifiedMode.current && a.redFromSelfReportOnly
    // Rule 8: a no-data Yellow says so. Simplified beginners still progress on a no-data Yellow, so their line is unchanged.
    val prescription = prescriptionHeadline(a.level, a.consecutiveReds, hold, hasData = a.hasData || LocalSimplifiedMode.current)
    val headline = stateHeadline(a.level, a.hasData)
    val cardDescription = "$headline, $prescription. Opens readiness details."
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // The whole card opens Readiness; "Connect heart rate" below is its own, separate click target.
        FlagCard(
            a.level,
            Modifier
                .testTag(TestTags.TODAY_READINESS)
                .clip(CardShape)
                .clickable(role = Role.Button, onClick = onOpen)
                .semantics(mergeDescendants = true) { contentDescription = cardDescription }
        ) {
            Text(
                headline, style = MaterialTheme.typography.headlineMedium, color = a.level.flagColor(),
                modifier = Modifier.testTag(TestTags.TODAY_READINESS_HEADLINE)
            )
            Text(
                prescription,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(readinessSignalsCaption(a, LocalSimplifiedMode.current), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
            if (state.canEditCheckIn) {
                Text("How do you feel today?", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                // Chips are their own click targets: tapping one answers, it does not open Readiness.
                com.autofit.presentation.common.ui.CheckInChips(selected = a.checkIn, onSelect = onCheckIn, onToday = true)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextAction("See details", onClick = onOpen, showChevron = true)
                if (state.healthConnect == HealthConnectAvailability.PermissionsNotGranted) {
                    TextAction("Connect heart rate", onClick = onConnect)
                }
            }
        }
    }
}

@Composable
private fun UpNextSection(state: TodayUiState, onStart: () -> Unit, onChooseAnother: () -> Unit) {
    // Light theme: tinted card surface instead of solid black, so it no longer outweighs the readiness card (profile-today-polish §2.3).
    val c = upNextColors(AutoFitTheme.colors)
    TintCard(c.card, c.border, Modifier.testTag(TestTags.TODAY_UPNEXT)) {
        Text("Up next", style = MaterialTheme.typography.labelSmall, color = c.caption)
        val next = state.upNext
        if (next == null) {
            Text("No routine yet", style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp), color = c.title, modifier = Modifier.padding(top = 4.dp))
            TextAction("Build one", color = c.title, onClick = onChooseAnother)
            return@TintCard
        }
        Text(next.day.dayName, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp), color = c.title, modifier = Modifier.padding(top = 4.dp))
        Text(
            next.exerciseSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = c.secondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            exerciseAndSetCount(next.exerciseCount, next.setCount),
            style = MaterialTheme.typography.labelSmall,
            color = c.caption,
            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
        )
        Button(
            onClick = onStart,
            shape = RoundedCornerShape(25.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.button, contentColor = c.onButton),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag(TestTags.TODAY_START_UPNEXT)
        ) { Text("Start workout", style = MaterialTheme.typography.labelLarge) }
        TextAction("Choose another day", color = c.title, onClick = onChooseAnother, showChevron = true)
    }
}

@Composable
private fun WeekSection(week: WeekProgress, streakWeeks: Int, cardioDoneMin: Int = 0, cardioPlannedMin: Int = 0) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("This week", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(weekCountText(week.count, week.goal), style = MaterialTheme.typography.labelMedium)
        }
        val letters = listOf("M", "T", "W", "T", "F", "S", "S")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            week.days.forEachIndexed { i, day -> DayCircle(letters[i], day) }
        }
        Text(weekCaption(streakWeeks, week.goal), style = MaterialTheme.typography.labelSmall)
        // Hidden when the active routine has no cardio.
        if (cardioPlannedMin > 0) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Cardio this week", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(cardioWeekText(cardioDoneMin, cardioPlannedMin), style = MaterialTheme.typography.labelMedium)
            }
            Text(CARDIO_WEEK_CAPTION, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DayCircle(letter: String, day: DayFlag) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val base = Modifier.size(32.dp).clip(CircleShape)
        val styled = when {
            day.done -> base.background(AutoFitTheme.colors.Done)
            day.isToday -> base.border(BorderStroke(1.4.dp, AutoFitTheme.colors.Ink), CircleShape)
            else -> base.background(AutoFitTheme.colors.Fill)
        }
        Box(styled, contentAlignment = Alignment.Center) {
            if (day.done) Icon(Icons.Filled.Check, contentDescription = "Workout done", tint = AutoFitTheme.colors.OnDone, modifier = Modifier.size(16.dp))
        }
        Text(letter, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun InsightsSection(insights: List<Insight>) {
    if (insights.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        insights.forEach { insight ->
            // A small highlight card with an icon by kind, not a bullet list (profile-today-polish §2.3). Text unchanged.
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        insightIcon(insightIconKind(insight)),
                        contentDescription = null,
                        tint = if (insight is Insight.DeloadDue) AutoFitTheme.colors.Fatigued else AutoFitTheme.colors.Ink,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(insightText(insight), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun WeeklyBarsSection(state: TodayUiState) {
    if (state.weeklyBars.isEmpty()) return
    AppCard {
        Text("Workouts per week", style = MaterialTheme.typography.titleMedium)
        Text("Last ${plural(state.weeklyBars.size, "week", "weeks")}", style = MaterialTheme.typography.labelSmall)
        val counts = state.weeklyBars.map { it.count }
        BarChart(
            values = counts,
            labels = state.weeklyBars.map { weekLabel(it.weekStart) },
            goal = state.goalPerWeek,
            contentDescription = barChartDescription(counts, state.goalPerWeek),
            barColor = AutoFitTheme.colors.Done,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
private fun BodySection(state: TodayUiState, onAll: () -> Unit, onLogWeight: () -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Body", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextAction("All", onClick = onAll)
        }
        val weight = state.weight
        if (weight.latest == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Log your weight to see your trend.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                StepperButton("+", "Log weight", onLogWeight, enabled = true, container = AutoFitTheme.colors.Surface)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(formatMeasurement(MeasurementType.WEIGHT, weight.latest!!), style = MaterialTheme.typography.headlineMedium)
                    // No colour on the change: up or down is not good or bad by itself.
                    weight.change?.let {
                        Text(
                            formatMeasurementChange(MeasurementType.WEIGHT, it, AutoFitConstants.MEASUREMENT_TREND_DAYS),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Sparkline(weight.points.map { it.second }, Modifier.weight(1f).padding(horizontal = 12.dp))
                StepperButton("+", "Log weight", onLogWeight, enabled = true, container = AutoFitTheme.colors.Surface)
            }
        }
        val extra = buildList {
            state.latestBodyFat?.let { add("Body fat ${formatMeasurement(MeasurementType.BODY_FAT, it)}") }
            state.latestWaist?.let { add("Waist ${formatMeasurement(MeasurementType.WAIST, it)}") }
        }
        if (extra.isNotEmpty()) {
            Text(extra.joinToString("   "), style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun RecentPrsSection(prs: List<RecentPr>, nowMillis: Long, zone: ZoneId, onOpenExercise: (Long) -> Unit) {
    if (prs.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Recent personal bests", style = MaterialTheme.typography.titleMedium)
        prs.forEach { pr ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpenExercise(pr.exercise.exerciseId) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(pr.exercise.name, style = MaterialTheme.typography.titleSmall)
                    Text(formatRelativeDay(pr.finishedAt.toEpochMilli(), nowMillis, zone), style = MaterialTheme.typography.labelMedium)
                }
                Text(formatSetText(pr.exercise, pr.set), style = MaterialTheme.typography.bodyLarge, color = AutoFitTheme.colors.TextBody)
            }
        }
    }
}

// ---- Previews ----

private val PreviewToday = LocalDate.of(2026, 11, 4)

private fun fullState() = TodayUiState(
    isLoading = false, today = PreviewToday,
    assessment = Assessment(ReadinessLevel.GREEN, 1.7f, 60, 61, 0.5f, PreviewToday.minusDays(2), "Push A", 0, false, emptyList()),
    healthConnect = HealthConnectAvailability.PermissionsNotGranted,
    hasRoutine = true,
    upNext = UpNext(
        RoutineDay("Pull A", listOf(RoutineExercise("Barbell Row", 4, 6, 10, 2f))),
        "Barbell Row, Lat Pulldown, Face Pull", 5, 16
    ),
    week = WeekProgress(
        (0L..6L).map { DayFlag(PreviewToday.minusDays(2).plusDays(it), done = it == 0L || it == 1L, isToday = it == 2L) }, 2, 4
    ),
    streakWeeks = 3,
    insights = listOf(Insight.WeeklyGoal(4, 4), Insight.BestImprover("Squat", 12.0)),
    weeklyBars = (0..7).map { WeekCount(PreviewToday.minusWeeks((7 - it).toLong()), listOf(2, 3, 4, 3, 0, 4, 3, 2)[it]) },
    goalPerWeek = 4,
    weight = MeasurementTrend(78.4, -1.2, emptyList()),
    latestBodyFat = 18.5,
    recentPrs = listOf(
        RecentPr(1, CompletedExercise(1, "Barbell Bench Press", false, emptyList()), LoggedSet(1, 105f, 8, 2f), java.time.Instant.parse("2026-11-02T10:00:00Z"))
    ),
    nowMillis = java.time.Instant.parse("2026-11-04T12:00:00Z").toEpochMilli()
)

@Preview(name = "Dark", showBackground = true, backgroundColor = 0xFF0B0B0B, uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 2000)
@Preview(showBackground = true, heightDp = 2000)
@Composable
private fun TodayFullPreview() {
    AutoFitTheme { TodayContent(fullState(), ZoneId.of("UTC"), {}, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun TodayFreshInstallPreview() {
    AutoFitTheme {
        TodayContent(
            TodayUiState(
                isLoading = false, today = PreviewToday,
                assessment = Assessment(ReadinessLevel.YELLOW, null, null, null, null, null, null, 0, false, listOf("Not enough data yet")),
                week = WeekProgress((0L..6L).map { DayFlag(PreviewToday.minusDays(2).plusDays(it), false, it == 2L) }, 0, 3),
                weeklyBars = (0..7).map { WeekCount(PreviewToday.minusWeeks((7 - it).toLong()), 0) }
            ),
            ZoneId.of("UTC"), {}, {}, {}, {}, {}, {}, {}, {}
        )
    }
}

private fun insightIcon(kind: InsightIconKind): ImageVector = when (kind) {
    InsightIconKind.TREND_UP -> Icons.AutoMirrored.Filled.TrendingUp
    InsightIconKind.GOAL -> Icons.Filled.CheckCircle
    InsightIconKind.TIP -> Icons.Outlined.Lightbulb
}
