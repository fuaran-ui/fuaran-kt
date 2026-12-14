// SPDX-License-Identifier: Apache-2.0
// Copyright Diametrical Ltd.
package fuaran.renderer

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import fuaran.ui.Appearance
import fuaran.ui.AvailabilityState
import fuaran.ui.BoxRole
import fuaran.ui.ConcreteAppearance
import fuaran.ui.ConcreteSurface
import fuaran.ui.Emphasis
import fuaran.ui.FocusState
import fuaran.ui.JsonArray
import fuaran.ui.JsonObject
import fuaran.ui.JsonString
import fuaran.ui.LiteralText
import fuaran.ui.Node
import fuaran.ui.PointerState
import fuaran.ui.ResolvedPaint
import fuaran.ui.ResolvedTheme
import fuaran.ui.RuntimeState
import fuaran.ui.Select
import fuaran.ui.SelectOptionGroup
import fuaran.ui.SelectionState
import fuaran.ui.SemanticStyle
import fuaran.ui.StaticBinding
import fuaran.ui.StyleWeight
import fuaran.ui.SurfacePolarity
import fuaran.ui.SurfaceRole
import fuaran.ui.ThemeMode
import fuaran.ui.ToneVariant
import fuaran.ui.decodeNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Phase 545 Material tone-bridge gate. Two properties:
 *
 *  1. **Pure tokens** (spacing / emphasis / heading typography) are scheme-independent and map
 *     monotonically over the density / emphasis vocabulary — asserted directly, no composition.
 *  2. **Tone colours differ between light and dark schemes.** The same [ToneVariant] token, resolved
 *     under [FuaranTheme] in light vs dark, yields a different container colour for every tone — the
 *     acceptance criterion "tone-mapped rendering differs visibly and correctly between light and
 *     dark". Captured from a real headless composition under Robolectric.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeTest {
    @Test
    fun spacingTokensAreMonotonicOverDensity() {
        assertTrue(FuaranSpacing.pad(StyleWeight.Compact).value < FuaranSpacing.pad(StyleWeight.Standard).value)
        assertTrue(FuaranSpacing.pad(StyleWeight.Standard).value < FuaranSpacing.pad(StyleWeight.Spacious).value)
        assertTrue(FuaranSpacing.gap(StyleWeight.Compact).value < FuaranSpacing.gap(StyleWeight.Spacious).value)
    }

    @Test
    fun emphasisTypographyScalesWithLoudness() {
        assertTrue(emphasisScale(Emphasis.Quiet) < emphasisScale(Emphasis.Normal))
        assertTrue(emphasisScale(Emphasis.Normal) < emphasisScale(Emphasis.Loud))
        assertEquals(1.0f, emphasisScale(Emphasis.Normal), 0.0001f)
    }

    @Test
    fun everyToneDiffersBetweenLightAndDarkSchemes() {
        val light = captureTones(darkTheme = false)
        val dark = captureTones(darkTheme = true)

        assertEquals(ToneVariant.entries.size, light.size)
        for (tv in ToneVariant.entries) {
            assertNotEquals(
                "tone $tv container must differ between light and dark schemes",
                light.getValue(tv),
                dark.getValue(tv),
            )
        }
    }

    @Test
    fun semanticStyleTonesMapOntoDistinctSwatches() {
        val swatches = mutableMapOf<ToneVariant, Color>()
        composeCapture { swatches[ToneVariant.Brand] = resolveStyle(SemanticStyle(tone = ToneVariant.Brand)).swatch.container }
        composeCapture { swatches[ToneVariant.Critical] = resolveStyle(SemanticStyle(tone = ToneVariant.Critical)).swatch.container }
        composeCapture { swatches[ToneVariant.Success] = resolveStyle(SemanticStyle(tone = ToneVariant.Success)).swatch.container }
        assertNotEquals(swatches[ToneVariant.Brand], swatches[ToneVariant.Critical])
        assertNotEquals(swatches[ToneVariant.Success], swatches[ToneVariant.Critical])
    }

    @Test
    fun selectOptionSectionsPreservesSourceOrderAndPutsUngroupedLast() {
        val source =
            JsonArray(
                listOf(
                    JsonObject(mapOf("label" to JsonString("A"), "value" to JsonString("a"))),
                    JsonObject(mapOf("label" to JsonString("U"), "value" to JsonString("u"))),
                    JsonObject(mapOf("label" to JsonString("B"), "value" to JsonString("b"))),
                ),
            )
        val groups = listOf(SelectOptionGroup(label = "Alpha", values = listOf("b", "a")))
        val sections = selectOptionSections(source, groups)
        assertEquals(2, sections.size)
        assertEquals("Alpha", sections[0].label)
        assertEquals(listOf("a", "b"), sections[0].options.map { it.value })
        assertEquals(null, sections[1].label)
        assertEquals(listOf("u"), sections[1].options.map { it.value })

        composeCapture {
            FuaranNode(
                Node(
                    id = "sel",
                    kind =
                        Select(
                            label = LiteralText("Pick"),
                            source = StaticBinding(source),
                            value = StaticBinding(JsonString("a")),
                            groups = groups,
                        ),
                ),
            )
            FuaranNode(Node(id = "txt", kind = fuaran.ui.Text(LiteralText("*literal*"))))
        }
    }

    @Test
    fun resolvedThemePropagatesInvertedLightChromeAndFiveStateLayersInCompose() {
        fun idle(bg: String, sb: String, fg: String, ob: String, sol: String, onSol: String): String =
            """{"subtleBg":"$bg","subtleBorder":"$sb","fg":"$fg","outlineBorder":"$ob","solidBg":"$sol","onSolid":"$onSol"}"""

        fun states(disFg: String, disBg: String, disBd: String, hovFg: String, hovBg: String, hovSol: String): String =
            """{"hoverSubtleBg":"$hovBg","activeSubtleBg":"#d1d9ea","hoverFg":"$hovFg","activeFg":"#062fc9","focusBorder":"#3b6bdf","hoverSolidBg":"$hovSol","activeSolidBg":"#0731c7","disabledBg":"$disBg","disabledFg":"$disFg","disabledBorder":"$disBd"}"""

        fun palette(pol: String, bg: String, ink: String, brandSol: String, rule: String): String {
            val i = idle("#e9f0ff", "#a9c5ff", ink, "#628ae3", brandSol, "#ffffff")
            val b = idle("#e9f0ff", "#a9c5ff", "#1d4ed8", "#628ae3", brandSol, "#ffffff")
            val c = idle("#fee2e2", "#fca5a5", "#b91c1c", "#dc2626", "#b91c1c", "#ffffff")
            val s = states("#646a70", "#edeeef", "#dde0e3", "#103fd2", "#dde4f4", "#1140d0")
            return """{"polarity":"$pol","baselines":{"surfaceBg":"$bg","primaryInk":"$ink","secondaryInk":"#474e55","mutedInk":"#646a70","decorativeRule":"$rule","controlBorder":"#83888d","focusRingColor":"#3b6bdf","selectionBg":"#e9f0ff","selectionInk":"#1d4ed8","selectionIndicator":"#1d4ed8"},"tones":{"default":$i,"subdued":$i,"brand":$b,"success":$i,"warning":$i,"critical":$c,"info":$i},"states":{"default":$s,"subdued":$s,"brand":$s,"success":$s,"warning":$s,"critical":$s,"info":$s}}"""
        }
        val lc = palette("LightSurface", "#ffffff", "#13161c", "#1d4ed8", "#dde0e3")
        val ch = palette("DarkSurface", "#161a23", "#eaeff7", "#366cf8", "#2d3544")
        val dk = palette("DarkSurface", "#0f1218", "#eaeff7", "#366cf8", "#2d3544")
        val th = """{"default":"#83888d","subdued":"#83888d","brand":"#628ae3","success":"#628ae3","warning":"#628ae3","critical":"#dc2626","info":"#628ae3"}"""
        val themeJson =
            """{"${'$'}type":"ResolvedTheme","designLanguageId":"compose-test","light":{"canvas":$lc,"region":$lc,"sunken":$lc,"chrome":$ch,"overlay":$lc},"dark":{"canvas":$dk,"region":$dk,"sunken":$dk,"chrome":$ch,"overlay":$dk},"scale":{"spacing":{"xs":"4px","lg":"16px"},"radius":{"sm":"4px","md":"6px"},"fontScale":{"base":"14px"},"fontWeight":{"regular":400},"lineHeight":{"normal":1.5},"borderWidth":"1px","focusRingWidth":"2px","focusRingOffset":"2px","buttonPadX":"12px","buttonPadY":"8px","fontSans":"sans","fontMono":"mono","fontDisplay":"display","chartSeriesHex":["#1a86ac"],"chartPositiveHex":"#21a766","chartNegativeHex":"#d3241b","chartNeutralHex":"#999999"},"legacyHoverBorders":$th,"legacyActiveBorders":$th,"sequentialRampHex":["#e9f0ff","#1d4ed8"],"divergingRampHex":["#b91c1c","#1d4ed8"],"rampLabelHex":"#13161c","boxSurfaceRules":[{"boxRole":"Navigation","surface":"Chrome"},{"boxRole":"Section","surface":"Region"}],"appearanceRules":[{"appearance":"Solid","nodeKind":"button","tone":"Brand"},{"appearance":"Outline","nodeKind":"button"},{"appearance":"Outline","boxRole":"Section","nodeKind":"box"}],"defaultAppearance":"Plain"}"""

        val theme = ResolvedTheme.tryDecode(themeJson)
        val nav = FuaranStyleResolver.resolve(
            theme = theme,
            mode = ThemeMode.Light,
            parentSurface = ConcreteSurface.Canvas,
            nodeKind = "Box",
            boxRole = BoxRole.Navigation,
        )
        assertEquals(ConcreteSurface.Chrome, nav.concreteSurface)
        assertEquals(SurfacePolarity.DarkSurface, nav.polarity)
        assertEquals("#161a23", nav.surfaceBg.hexString)

        val cta = FuaranStyleResolver.resolve(
            theme = theme,
            mode = ThemeMode.Light,
            parentSurface = nav.concreteSurface,
            nodeKind = "Button",
            tone = ToneVariant.Brand,
        )
        assertEquals(ConcreteSurface.Chrome, cta.concreteSurface)
        assertEquals(ConcreteAppearance.Solid, cta.concreteAppearance)
        assertEquals("#366cf8", cta.fill.wireString)
        assertEquals("#ffffff", cta.ink.hexString)

        val selectedHover = FuaranStyleResolver.resolve(
            theme = theme,
            mode = ThemeMode.Light,
            parentSurface = ConcreteSurface.Chrome,
            nodeKind = "Button",
            appearance = Appearance.Outline,
            runtime = RuntimeState(selection = SelectionState.Selected, pointer = PointerState.Hover),
        )
        assertEquals("#e9f0ff", selectedHover.fill.wireString)
        assertEquals("#1d4ed8", selectedHover.selectionIndicator?.hexString)

        val disabledSelected = FuaranStyleResolver.resolve(
            theme = theme,
            mode = ThemeMode.Light,
            parentSurface = ConcreteSurface.Chrome,
            nodeKind = "Button",
            appearance = Appearance.Outline,
            runtime = RuntimeState(
                selection = SelectionState.Selected,
                focus = FocusState.FocusVisible,
                availability = AvailabilityState.Disabled,
            ),
        )
        assertNull(disabledSelected.focusRing)
        assertEquals("#e9f0ff", disabledSelected.fill.wireString)

        val rootTree =
            decodeNode(
                """
                {
                  "id": "root",
                  "kind": {
                    "${'$'}type": "Box",
                    "layout": { "${'$'}type": "Auto" },
                    "role": "Main",
                    "children": [
                      {
                        "id": "nav",
                        "kind": {
                          "${'$'}type": "Box",
                          "layout": { "${'$'}type": "Auto" },
                          "role": "Navigation",
                          "children": [
                            { "id": "nav-btn", "kind": { "${'$'}type": "Button", "label": "Go", "onClick": { "${'$'}type": "Navigate", "route": "/go" } }, "style": { "tone": "Brand" } }
                          ]
                        }
                      },
                      { "id": "sec", "kind": { "${'$'}type": "Box", "layout": { "${'$'}type": "Auto" }, "role": "Section", "children": [ { "id": "div", "kind": { "${'$'}type": "Divider", "label": "Line" } } ] } }
                    ]
                  }
                }
                """.trimIndent(),
            )
        var capturedSurface: ConcreteSurface? = null
        runComposeUiTest {
            setContent {
                FuaranTheme(darkTheme = false, resolvedTheme = theme) {
                    capturedSurface = LocalFuaranSurface.current
                    FuaranNode(rootTree, BindingContext.Empty)
                }
            }
            waitForIdle()
        }
        assertEquals(ConcreteSurface.Canvas, capturedSurface)
    }

    // --- helpers ------------------------------------------------------------ //

    private fun captureTones(darkTheme: Boolean): Map<ToneVariant, Color> {
        val out = linkedMapOf<ToneVariant, Color>()
        runComposeUiTest {
            setContent {
                FuaranTheme(darkTheme = darkTheme) {
                    for (tv in ToneVariant.entries) out[tv] = tone(tv).container
                }
            }
            waitForIdle()
        }
        return out
    }

    private fun composeCapture(block: @Composable () -> Unit) {
        runComposeUiTest {
            setContent { FuaranTheme(darkTheme = false) { block() } }
            waitForIdle()
        }
    }
}
