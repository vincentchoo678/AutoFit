package com.autofit.domain.importing

import com.autofit.data.local.entity.MasterExerciseSeedData
import com.autofit.data.mapper.toDomain
import com.autofit.domain.model.MasterExercise
import java.time.ZoneId

/** Synthetic CSV files in app/src/test/resources/strong (never the owner's real export). */
internal fun strongResource(name: String): String =
    requireNotNull(object {}.javaClass.getResource("/strong/$name")) { "missing fixture $name" }.readText(Charsets.UTF_8)

internal val UTC: ZoneId = ZoneId.of("UTC")

/** The real seed library, with ids 1..n (the Room ids are assigned on insert). */
internal fun seedLibrary(): List<MasterExercise> =
    MasterExerciseSeedData.seedExercises.mapIndexed { i, e -> e.toDomain().copy(id = i + 1L) }

internal fun parsedSample(): StrongParseResult.Success = parseStrongCsv(strongResource("strong_sample.csv")) as StrongParseResult.Success

internal fun samplePlan(options: ImportOptions = ImportOptions()): ImportPlan {
    val p = parsedSample()
    return buildImportPlan(p.rows, p.invalidRows, options, UTC)
}
