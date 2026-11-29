package com.example.caprichometro.infrastructure.ui.theme

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.pow

/**
 * Verifies WCAG 2.1/2.2 sRGB relative luminance contrast ratios for critical
 * active text, icons, controls, and non-text UI affordances.
 */
class WcagContrastVerificationTest {

    @Test
    fun activeTextAndBadgesMeetWcagAaMinimumContrast() {
        // Home pending requests red badge (#FFFFFF on #C62828)
        assertContrastAtLeast(0xFFFFFF, 0xC62828, 4.5, "Home badge text")
        // Profile destructive actions (#FF6B6B on #1C1C1E CardSurface & #2A1416 Delete CTA)
        assertContrastAtLeast(0xFF6B6B, 0x1C1C1E, 4.5, "Remove avatar action")
        assertContrastAtLeast(0xFF6B6B, 0x2A1416, 4.5, "Delete account CTA")
        // Memories footer (#8E8E93 on #0D0D0D)
        assertContrastAtLeast(0x8E8E93, 0x0D0D0D, 4.5, "Memories footer")
        // Edit bio placeholder (#8E8E93 on #161616)
        assertContrastAtLeast(0x8E8E93, 0x161616, 4.5, "Bio placeholder")
        // White text on 48% black scrim over the lightest MemoryCard gradient (#D99B66)
        val scrimBgLight = blendAlpha(0x000000, 0.48, 0xD99B66)
        assertContrastAtLeast(0xFFFFFF, scrimBgLight, 4.5, "Memory card title over light gradient + scrim")
        val scrimSubtitle = blendAlpha(0xFFFFFF, 0.90, scrimBgLight)
        assertContrastAtLeast(scrimSubtitle, scrimBgLight, 4.5, "Memory card subtitle over light gradient + scrim")
    }

    @Test
    fun interactiveNonTextUiAndIndicatorsMeetWcagMinimumContrast() {
        // DecisionDonutChart inactive track (#686D5B on #1C1C1E)
        assertContrastAtLeast(0x686D5B, 0x1C1C1E, 3.0, "DecisionDonutChart track")
        // BottomSheet drag handles (#787880 on #161616)
        assertContrastAtLeast(0x787880, 0x161616, 3.0, "ModalBottomSheet drag handle")
        // AuthScreen loading spinner (#FFFFFF on DarkGray #444444)
        assertContrastAtLeast(0xFFFFFF, 0x444444, 3.0, "AuthScreen submit spinner")
        // Unfocused OutlinedTextField borders (#65656E on #121212, #0F0F0F, #161616)
        assertContrastAtLeast(0x65656E, 0x121212, 3.0, "Auth OutlinedTextField border")
        assertContrastAtLeast(0x65656E, 0x0F0F0F, 3.0, "Caprice OutlinedTextField border")
        assertContrastAtLeast(0x65656E, 0x161616, 3.0, "Bio OutlinedTextField border")
    }

    private fun assertContrastAtLeast(fgHex: Int, bgHex: Int, minimum: Double, label: String) {
        val ratio = contrastRatio(fgHex, bgHex)
        assertTrue(
            ratio >= minimum,
            "$label contrast $ratio was below $minimum:1"
        )
    }

    private fun contrastRatio(fgHex: Int, bgHex: Int): Double {
        val l1 = relativeLuminance(fgHex)
        val l2 = relativeLuminance(bgHex)
        val bright = maxOf(l1, l2)
        val dark = minOf(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    private fun relativeLuminance(rgbHex: Int): Double {
        val r = linearize(((rgbHex shr 16) and 0xFF) / 255.0)
        val g = linearize(((rgbHex shr 8) and 0xFF) / 255.0)
        val b = linearize((rgbHex and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linearize(channel: Double): Double =
        if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private fun blendAlpha(fgHex: Int, alpha: Double, bgHex: Int): Int {
        val r = (((fgHex shr 16) and 0xFF) * alpha + ((bgHex shr 16) and 0xFF) * (1.0 - alpha)).toInt().coerceIn(0, 255)
        val g = (((fgHex shr 8) and 0xFF) * alpha + ((bgHex shr 8) and 0xFF) * (1.0 - alpha)).toInt().coerceIn(0, 255)
        val b = ((fgHex and 0xFF) * alpha + (bgHex and 0xFF) * (1.0 - alpha)).toInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or b
    }
}
