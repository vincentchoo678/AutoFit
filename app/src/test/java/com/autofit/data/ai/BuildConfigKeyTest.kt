package com.autofit.data.ai

import com.autofit.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * api-proxy spec §2: the Gradle wiring, not only selectAiTransport, keeps the key out of the APK. The key value itself is never
 * read or printed here.
 */
class BuildConfigKeyTest {

    private val gradle: String by lazy {
        // Unit tests run from the module directory; fall back to the project root.
        listOf(File("build.gradle.kts"), File("app/build.gradle.kts")).first { it.exists() && it.readText().contains("CLAUDE_API_KEY") }.readText()
    }

    @Test fun thisBuild_carriesAKey_onlyWhenItOptedIntoTheDirectKey() {
        assertEquals(BuildConfig.USE_DIRECT_KEY, BuildConfig.CLAUDE_API_KEY.isNotEmpty())
    }

    @Test fun defaultConfig_compilesAnEmptyKey_andTheFlagOff() {
        val defaultConfig = gradle.substringAfter("defaultConfig {").substringBefore("\n    }")
        assertTrue(defaultConfig.contains("""buildConfigField("String", "CLAUDE_API_KEY", quoted(""))"""))
        assertTrue(defaultConfig.contains("""buildConfigField("boolean", "USE_DIRECT_KEY", "false")"""))
        assertTrue("the real key must not be wired in defaultConfig", !defaultConfig.contains("claudeApiKey"))
    }

    @Test fun theRealKey_isWiredOnlyInsideTheDebugOptIn() {
        assertEquals(1, Regex("""quoted\(claudeApiKey\)""").findAll(gradle).count())
        val debugBlock = gradle.substringAfter("        debug {").substringBefore("\n        }")
        assertTrue(debugBlock.contains("if (useDirectKey && claudeApiKey.isNotBlank())"))
        assertTrue(debugBlock.contains("quoted(claudeApiKey)"))
        val releaseBlock = gradle.substringAfter("        release {").substringBefore("\n        }")
        assertTrue("release must never reference the key", !releaseBlock.contains("claudeApiKey"))
    }
}
