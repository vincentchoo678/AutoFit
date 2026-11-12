package com.autofit.presentation.measurements

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.history.DateBounds
import com.autofit.domain.measurements.Measurement
import com.autofit.domain.measurements.MeasurementRepository
import com.autofit.domain.measurements.MeasurementTrend
import com.autofit.domain.measurements.MeasurementType
import com.autofit.domain.measurements.measurementTrend
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StatBlock
import com.autofit.presentation.common.ui.StepperButton
import com.autofit.presentation.common.ui.charts.ChartPoint
import com.autofit.presentation.common.ui.charts.LineChart
import com.autofit.presentation.history.shortDate
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.today.formatMeasurement
import com.autofit.presentation.today.formatMeasurementChange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

// ---------------------------------------------------------------- list

class MeasurementsViewModel(private val repository: MeasurementRepository) : ViewModel() {
    private val _latest = MutableStateFlow<Map<MeasurementType, Measurement>>(emptyMap())
    val latest: StateFlow<Map<MeasurementType, Measurement>> = _latest.asStateFlow()

    init {
        viewModelScope.launch { repository.observeLatestAll().collect { _latest.value = it } }
    }

    fun add(type: MeasurementType, value: Double) {
        viewModelScope.launch { repository.add(type, value, Instant.now()) }
    }

    class Factory(private val repository: MeasurementRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MeasurementsViewModel(repository) as T
    }
}

@Composable
fun MeasurementsScreen(
    viewModel: MeasurementsViewModel,
    onBack: () -> Unit,
    onOpenDetail: (MeasurementType) -> Unit,
    modifier: Modifier = Modifier
) {
    val latest by viewModel.latest.collectAsStateWithLifecycle()
    var logType by rememberSaveable { mutableStateOf<String?>(null) }

    logType?.let { name ->
        MeasurementType.entries.firstOrNull { it.name == name }?.let { type ->
            LogMeasurementSheet(
                type = type,
                latest = latest[type]?.value,
                onSave = {
                    viewModel.add(type, it)
                    logType = null
                },
                onDismiss = { logType = null }
            )
        }
    }

    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Measurements", onBack = onBack)
        MeasurementsContent(latest, onOpenDetail, onLog = { logType = it.name })
    }
}

@Composable
fun MeasurementsContent(
    latest: Map<MeasurementType, Measurement>,
    onOpenDetail: (MeasurementType) -> Unit,
    onLog: (MeasurementType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ScreenHeader(title = "Body measurements", modifier = Modifier.padding(bottom = 12.dp))
        MeasurementType.entries.forEach { type ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpenDetail(type) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(type.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    latest[type]?.let { formatMeasurement(type, it.value) } ?: "--",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (latest[type] == null) AutoFitTheme.colors.TextDisabled else AutoFitTheme.colors.Ink,
                    modifier = Modifier.padding(end = 12.dp)
                )
                StepperButton("+", "Log ${type.label.lowercase()}", { onLog(type) }, enabled = true)
            }
            SectionDivider()
        }
    }
}

// ---------------------------------------------------------------- detail

class MeasurementDetailViewModel(
    val type: MeasurementType,
    private val repository: MeasurementRepository
) : ViewModel() {
    private val _entries = MutableStateFlow<List<Measurement>>(emptyList())
    /** Newest first. */
    val entries: StateFlow<List<Measurement>> = _entries.asStateFlow()

    init {
        viewModelScope.launch { repository.observe(type).collect { _entries.value = it } }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    class Factory(private val type: MeasurementType, private val repository: MeasurementRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MeasurementDetailViewModel(type, repository) as T
    }
}

@Composable
fun MeasurementDetailScreen(viewModel: MeasurementDetailViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = viewModel.type.label, onBack = onBack)
        MeasurementDetailContent(viewModel.type, entries, Instant.now(), ZoneId.systemDefault(), viewModel::delete)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasurementDetailContent(
    type: MeasurementType,
    entriesNewestFirst: List<Measurement>,
    now: Instant,
    zone: ZoneId,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val trend: MeasurementTrend = measurementTrend(entriesNewestFirst, now)
    val oldestFirst = entriesNewestFirst.asReversed()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            StatBlock(trend.latest?.let { formatMeasurement(type, it) }, "Latest")
            StatBlock(
                trend.change?.let { formatMeasurementChange(type, it, AutoFitConstants.MEASUREMENT_TREND_DAYS) },
                "Change", valueColor = AutoFitTheme.colors.TextSecondary
            )
        }

        if (oldestFirst.size < 2) {
            AppCard { Text("Log at least two entries to see a trend.", style = MaterialTheme.typography.bodyLarge) }
        } else {
            // Same chart as exercise progress (axis, year row, scrubber); here it always spans all entries.
            val chartPoints = oldestFirst.map {
                ChartPoint(it.measuredAt.atZone(zone).toLocalDate(), it.value, formatMeasurement(type, it.value))
            }
            LineChart(
                points = chartPoints,
                bounds = DateBounds(chartPoints.first().date, chartPoints.last().date),
                formatY = { String.format(java.util.Locale.US, "%.1f", it) },
                contentDescription = "${type.label} from ${formatMeasurement(type, oldestFirst.first().value)} to " +
                    formatMeasurement(type, oldestFirst.last().value) + " over ${oldestFirst.size} entries."
            )
        }

        if (entriesNewestFirst.isNotEmpty()) {
            SectionDivider()
            entriesNewestFirst.forEach { entry ->
                key(entry.id) { EntryRow(type, entry, zone) { onDelete(entry.id) } }
            }
        }
    }
}

/** Swipe left deletes the entry (Fatigued background), the same pattern as the other swipe-to-delete rows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryRow(type: MeasurementType, entry: Measurement, zone: ZoneId, onDelete: () -> Unit) {
    val currentOnDelete by rememberUpdatedState(onDelete)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target == SwipeToDismissBoxValue.EndToStart) {
                currentOnDelete()
                true
            } else {
                false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(AutoFitTheme.colors.Fatigued, RoundedCornerShape(8.dp)).padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd
            ) { Text("Delete", style = MaterialTheme.typography.labelLarge, color = AutoFitTheme.colors.OnInk) }
        }
    ) {
        Row(
            Modifier.fillMaxWidth().background(AutoFitTheme.colors.Surface).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(shortDate(entry.measuredAt.atZone(zone).toLocalDate()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(formatMeasurement(type, entry.value), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Preview(showBackground = true, heightDp = 600)
@Composable
private fun MeasurementDetailPreview() {
    val now = Instant.parse("2026-11-04T12:00:00Z")
    fun m(id: Long, days: Long, v: Double) = Measurement(id, MeasurementType.WEIGHT, v, now.minusSeconds(days * 86_400))
    AutoFitTheme {
        MeasurementDetailContent(
            MeasurementType.WEIGHT, listOf(m(3, 0, 78.0), m(2, 14, 78.9), m(1, 33, 79.6)), now, ZoneId.of("UTC"), {}
        )
    }
}

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun MeasurementsListPreview() {
    AutoFitTheme {
        MeasurementsContent(
            mapOf(MeasurementType.WEIGHT to Measurement(1, MeasurementType.WEIGHT, 78.4, Instant.now())), {}, {}
        )
    }
}
