package com.autofit.presentation.theme

import androidx.compose.ui.graphics.Color
import com.autofit.domain.settings.ThemeChoice
import com.autofit.domain.settings.resolveDark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ThemeTest {

    // ---- ThemeChoice resolution ----

    @Test fun system_followsTheSystemFlag() {
        assertTrue(ThemeChoice.SYSTEM.resolveDark(systemIsDark = true))
        assertFalse(ThemeChoice.SYSTEM.resolveDark(systemIsDark = false))
    }

    @Test fun lightAndDark_ignoreTheSystemFlag() {
        assertFalse(ThemeChoice.LIGHT.resolveDark(systemIsDark = true))
        assertFalse(ThemeChoice.LIGHT.resolveDark(systemIsDark = false))
        assertTrue(ThemeChoice.DARK.resolveDark(systemIsDark = true))
        assertTrue(ThemeChoice.DARK.resolveDark(systemIsDark = false))
    }

    // ---- palette ----

    private fun tokens(p: AutoFitPalette): Map<String, Any> = mapOf(
        "Ink" to p.Ink, "OnInk" to p.OnInk, "Surface" to p.Surface, "Fill" to p.Fill, "Divider" to p.Divider,
        "Outline" to p.Outline, "TextSecondary" to p.TextSecondary, "TextBody" to p.TextBody,
        "TextDisabled" to p.TextDisabled, "Recovered" to p.Recovered, "Moderate" to p.Moderate,
        "Fatigued" to p.Fatigued, "Done" to p.Done, "OnDone" to p.OnDone, "RecoveredDark" to p.RecoveredDark, "ModerateDark" to p.ModerateDark,
        "FatiguedDark" to p.FatiguedDark, "FatiguedOutline" to p.FatiguedOutline, "SheetHandle" to p.SheetHandle,
        "FillPressed" to p.FillPressed, "LaterTickOutline" to p.LaterTickOutline, "Scrim" to p.Scrim,
        "InkCard" to p.InkCard, "InkCardBorder" to p.InkCardBorder, "OnInkCardSecondary" to p.OnInkCardSecondary,
        "InkCardCaption" to p.InkCardCaption, "CardTintAlpha" to p.CardTintAlpha, "PillTintAlpha" to p.PillTintAlpha,
        "ModeratePillTintAlpha" to p.ModeratePillTintAlpha, "InactiveSegmentAlpha" to p.InactiveSegmentAlpha
    )

    @Test fun everyTokenDiffersBetweenLightAndDark_exceptWhereIntended() {
        val light = tokens(LightPalette)
        val dark = tokens(DarkPalette)
        assertEquals(light.keys, dark.keys)
        light.keys.forEach { name -> assertNotEquals("$name should differ", light[name], dark[name]) }
        // Intended to be the same in both themes: text on the prominent card is white (black card / dark Fill card).
        assertEquals(LightPalette.OnInkCard, DarkPalette.OnInkCard)
    }

    @Test fun darkIsTheInvertedMonochrome() {
        assertEquals(Color(0xFFFFFFFF), DarkPalette.Ink)
        assertEquals(Color(0xFF000000), DarkPalette.OnInk)
        assertEquals(Color(0xFF0B0B0B), DarkPalette.Surface)
        assertEquals(Color(0xFF1A1A1A), DarkPalette.InkCard) // a white card would glare
        assertEquals(DarkPalette.Outline, DarkPalette.InkCardBorder)
        assertEquals(Color.Transparent, LightPalette.InkCardBorder) // light mode: no border, looks as before
        assertEquals(0.14f, DarkPalette.CardTintAlpha)
        assertEquals(0.22f, DarkPalette.PillTintAlpha)
        assertTrue(DarkPalette.isDark && !LightPalette.isDark)
    }

    // ---- contrast (WCAG) ----

    private fun lin(v: Float) = if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    private fun lum(c: Color) = 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    private fun ratio(a: Color, b: Color): Double {
        val (hi, lo) = lum(a).coerceAtLeast(lum(b)) to lum(a).coerceAtMost(lum(b))
        return (hi + 0.05) / (lo + 0.05)
    }
    private fun over(fg: Color, bg: Color, alpha: Float) = Color(
        fg.red * alpha + bg.red * (1 - alpha), fg.green * alpha + bg.green * (1 - alpha), fg.blue * alpha + bg.blue * (1 - alpha)
    )

    @Test fun darkTheme_bodyTextAndFlagHeadlinesAreAtLeast4_5() {
        val p = DarkPalette
        listOf(p.Ink, p.TextBody, p.TextSecondary).forEach { assertTrue(ratio(it, p.Surface) >= 4.5); assertTrue(ratio(it, p.Fill) >= 4.5) }
        listOf(p.Recovered to p.RecoveredDark, p.Moderate to p.ModerateDark, p.Fatigued to p.FatiguedDark).forEach { (flag, text) ->
            val card = over(flag, p.Surface, p.CardTintAlpha)
            val pill = over(flag, p.Surface, p.PillTintAlpha)
            assertTrue("flag on surface", ratio(flag, p.Surface) >= 4.5)
            assertTrue("flag headline on card", ratio(flag, card) >= 4.5)
            assertTrue("pill text", ratio(text, pill) >= 4.5)
            assertTrue("card text", ratio(text, card) >= 4.5)
        }
        assertTrue(ratio(p.OnInkCard, p.InkCard) >= 4.5)
        assertTrue(ratio(p.OnInkCardSecondary, p.InkCard) >= 4.5)
        assertTrue(ratio(p.InkCardCaption, p.InkCard) >= 4.5)
    }

    // profile-today-polish §3 row 11: every Up next text colour, light and dark, at least 4.5:1 on its card / button.
    @Test fun upNextCard_textIsAtLeast4_5_inBothThemes() {
        listOf(LightPalette, DarkPalette).forEach { p ->
            val c = com.autofit.presentation.today.upNextColors(p)
            listOf(c.title, c.secondary, c.caption).forEach { assertTrue("dark=${p.isDark}", ratio(it, c.card) >= 4.5) }
            assertTrue("button text dark=${p.isDark}", ratio(c.onButton, c.button) >= 4.5)
        }
    }

    // Non-text UI (a filled circle / bar and the check on it) needs 3:1.
    @Test fun doneToken_hasAtLeast3to1_againstTheSurface_andTheCheckOnIt_inBothThemes() {
        listOf(LightPalette, DarkPalette).forEach { p ->
            assertTrue("Done vs Surface (dark=${p.isDark})", ratio(p.Done, p.Surface) >= 3.0)
            assertTrue("OnDone vs Done (dark=${p.isDark})", ratio(p.OnDone, p.Done) >= 3.0)
        }
    }

    @Test fun lightTheme_unchangedValues_bodyTextAndPillTextPass() {
        // Light is deliberately identical to before; its known weak spots (amber headline on a tinted card,
        // TextSecondary on Fill) are listed in the report, not asserted here.
        val p = LightPalette
        assertTrue(ratio(p.Ink, p.Surface) >= 4.5)
        assertTrue(ratio(p.TextBody, p.Surface) >= 4.5)
        listOf(p.Recovered to p.RecoveredDark, p.Moderate to p.ModerateDark, p.Fatigued to p.FatiguedDark).forEach { (flag, text) ->
            assertTrue(ratio(text, over(flag, p.Surface, p.PillTintAlpha)) >= 4.5)
        }
    }
}
