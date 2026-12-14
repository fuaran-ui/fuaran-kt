// SPDX-License-Identifier: Apache-2.0
// Copyright Diametrical Ltd.
package fuaran.renderer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fuaran.ui.Appearance
import fuaran.ui.AvailabilityState
import fuaran.ui.BoxRole
import fuaran.ui.BoxSurfaceRule
import fuaran.ui.ConcreteAppearance
import fuaran.ui.ConcreteSurface
import fuaran.ui.Emphasis
import fuaran.ui.FocusState
import fuaran.ui.ResolvedPaint
import fuaran.ui.ResolvedStateStyle
import fuaran.ui.ResolvedTheme
import fuaran.ui.Rgba8
import fuaran.ui.RuntimeState
import fuaran.ui.SelectionState
import fuaran.ui.SemanticStyle
import fuaran.ui.StyleWeight
import fuaran.ui.SurfacePolarity
import fuaran.ui.SurfaceRole
import fuaran.ui.ThemeMode
import fuaran.ui.ToneVariant
import fuaran.ui.ValidationState
import java.util.Locale

/**
 * The Material tone bridge (Phase 545) — the Kotlin twin of the Swift tone bridge.
 *
 * The wire's semantic style vocabulary (the Phase 12-H styling contract: [ToneVariant],
 * [Emphasis], [StyleWeight], [SemanticStyle]) is mapped onto a **Material 3 theme layer** so
 * server-emitted styling *intent* renders with native Android styling and adapts to the platform
 * light/dark scheme with no per-node colour handling.
 *
 * The design is deliberately Material-idiomatic: [FuaranTheme] installs a `MaterialTheme`
 * (light or dark [androidx.compose.material3.ColorScheme]) **and** a scheme-matched
 * [FuaranTonePalette] via [LocalFuaranTones]. Renderers read a tone through the [tone] composable;
 * because the palette is provided per-scheme, the same tone token resolves
 * to different, scheme-correct colours in light vs dark — that is the acceptance-criterion "differs
 * visibly and correctly between light and dark".
 *
 * Spacing ([FuaranSpacing]) and emphasis/heading typography are **pure** (scheme-independent) and
 * unit-testable without a composition.
 */

// --------------------------------------------------------------------------- //
// Tone colour tokens
// --------------------------------------------------------------------------- //

/** A resolved tone swatch: a filled container, its readable foreground, and an accent for emphasis. */
data class ToneSwatch(val container: Color, val onContainer: Color, val accent: Color)

/**
 * The full tone palette for one platform scheme. Both a light and a dark instance exist
 * ([LightTones] / [DarkTones]); [FuaranTheme] provides the scheme-appropriate one so a tone token
 * is scheme-aware by construction.
 */
data class FuaranTonePalette(
    val default: ToneSwatch,
    val subdued: ToneSwatch,
    val brand: ToneSwatch,
    val success: ToneSwatch,
    val warning: ToneSwatch,
    val critical: ToneSwatch,
    val info: ToneSwatch,
) {
    fun swatch(tone: ToneVariant): ToneSwatch =
        when (tone) {
            ToneVariant.Default -> default
            ToneVariant.Subdued -> subdued
            ToneVariant.Brand -> brand
            ToneVariant.Success -> success
            ToneVariant.Warning -> warning
            ToneVariant.Critical -> critical
            ToneVariant.Info -> info
        }
}

// Light-scheme tones — higher-luminance containers with dark foregrounds (Material tonal-surface feel).
val LightTones =
    FuaranTonePalette(
        default = ToneSwatch(Color(0xFFF2F2F5), Color(0xFF1B1B1F), Color(0xFF3A3A40)),
        subdued = ToneSwatch(Color(0xFFE6E6EA), Color(0xFF5A5A62), Color(0xFF74747C)),
        brand = ToneSwatch(Color(0xFFDCE3FF), Color(0xFF001A41), Color(0xFF2D5BD0)),
        success = ToneSwatch(Color(0xFFD3F1DA), Color(0xFF04361A), Color(0xFF1E7B45)),
        warning = ToneSwatch(Color(0xFFFDE7C2), Color(0xFF3E2E00), Color(0xFF9A6A00)),
        critical = ToneSwatch(Color(0xFFFDDAD6), Color(0xFF410002), Color(0xFFBA1A1A)),
        info = ToneSwatch(Color(0xFFCFE7F5), Color(0xFF04303F), Color(0xFF0C6E93)),
    )

// Dark-scheme tones — low-luminance containers with light foregrounds (the paired counterpart).
val DarkTones =
    FuaranTonePalette(
        default = ToneSwatch(Color(0xFF2A2A2E), Color(0xFFE4E2E6), Color(0xFFC7C6CB)),
        subdued = ToneSwatch(Color(0xFF35353A), Color(0xFFB6B5BC), Color(0xFF9A9AA1)),
        brand = ToneSwatch(Color(0xFF15346F), Color(0xFFDBE1FF), Color(0xFFAEC6FF)),
        success = ToneSwatch(Color(0xFF14512C), Color(0xFFB9F0C5), Color(0xFF8AD6A2)),
        warning = ToneSwatch(Color(0xFF5C4200), Color(0xFFFCDFA6), Color(0xFFE7B45B)),
        critical = ToneSwatch(Color(0xFF93000A), Color(0xFFFFDAD6), Color(0xFFFFB4AB)),
        info = ToneSwatch(Color(0xFF00495F), Color(0xFFBCE7FA), Color(0xFF7FD0F0)),
    )

/** The ambient tone palette; defaults to the light set so tone reads work outside [FuaranTheme]. */
val LocalFuaranTones = staticCompositionLocalOf { LightTones }

/** Resolve a [ToneVariant] to its scheme-appropriate [ToneSwatch]. */
@Composable
fun tone(tone: ToneVariant): ToneSwatch = LocalFuaranTones.current.swatch(tone)

// --------------------------------------------------------------------------- //
// Spacing tokens (pure — scheme-independent)
// --------------------------------------------------------------------------- //

/** Spacing tokens keyed off the [StyleWeight] density vocabulary (Compact / Standard / Spacious). */
object FuaranSpacing {
    /** The inner padding a themed container applies at each density. */
    fun pad(weight: StyleWeight): Dp =
        when (weight) {
            StyleWeight.Compact -> 4.dp
            StyleWeight.Standard -> 8.dp
            StyleWeight.Spacious -> 14.dp
        }

    /** The gap between siblings at each density. */
    fun gap(weight: StyleWeight): Dp =
        when (weight) {
            StyleWeight.Compact -> 2.dp
            StyleWeight.Standard -> 6.dp
            StyleWeight.Spacious -> 12.dp
        }
}

// --------------------------------------------------------------------------- //
// Typography tokens (pure)
// --------------------------------------------------------------------------- //

/** The font weight the [Emphasis] facet maps to. */
fun emphasisWeight(emphasis: Emphasis): FontWeight =
    when (emphasis) {
        Emphasis.Quiet -> FontWeight.Light
        Emphasis.Normal -> FontWeight.Normal
        Emphasis.Loud -> FontWeight.Bold
    }

/** A relative type-scale multiplier the [Emphasis] facet maps to (1.0 = the base ramp). */
fun emphasisScale(emphasis: Emphasis): Float =
    when (emphasis) {
        Emphasis.Quiet -> 0.9f
        Emphasis.Normal -> 1.0f
        Emphasis.Loud -> 1.15f
    }

/** The base heading point size (before [emphasisScale]) for a style role x level. */
fun headingSizeSp(styleRole: String?, level: Int): Float {
    val base =
        when (level.coerceIn(1, 6)) {
            1 -> 26f
            2 -> 22f
            3 -> 19f
            4 -> 17f
            5 -> 15f
            else -> 13f
        }
    return when (styleRole) {
        "Lede" -> base * 1.1f
        "Eyebrow" -> 12f
        "Caption" -> 11f
        else -> base
    }
}

// --------------------------------------------------------------------------- //
// The theme wrapper
// --------------------------------------------------------------------------- //

/** Convert a decoded 8-bit sRGBA token directly into a Compose [Color] (zero OKLCH math). */
fun Rgba8.toComposeColor(): Color = Color(red = r, green = g, blue = b, alpha = a)

/** Optional compiled §21.1 [ResolvedTheme] driving O(1) surface/state lookups. */
val LocalFuaranResolvedTheme = staticCompositionLocalOf<ResolvedTheme?> { null }

/** Active [ThemeMode] installed by [FuaranTheme]. */
val LocalFuaranThemeMode = staticCompositionLocalOf { ThemeMode.Light }

/** Top-down concrete structural surface inherited from enclosing containers (1-byte enum). */
val LocalFuaranSurface = staticCompositionLocalOf { ConcreteSurface.Canvas }

/**
 * Pure cross-surface style resolver bridging §21.1 [ResolvedTheme] and legacy fallback tones.
 */
object FuaranStyleResolver {
    private val defaultFallbackBoxRules = listOf(
        BoxSurfaceRule(BoxRole.Main, ConcreteSurface.Canvas),
        BoxSurfaceRule(BoxRole.Section, ConcreteSurface.Region),
        BoxSurfaceRule(BoxRole.Navigation, ConcreteSurface.Region),
        BoxSurfaceRule(BoxRole.Header, ConcreteSurface.Region),
    )

    fun resolve(
        theme: ResolvedTheme?,
        mode: ThemeMode,
        parentSurface: ConcreteSurface,
        nodeKind: String,
        boxRole: BoxRole? = null,
        tone: ToneVariant = ToneVariant.Default,
        appearance: Appearance = Appearance.Auto,
        surface: SurfaceRole = SurfaceRole.Auto,
        runtime: RuntimeState = RuntimeState.IDLE,
    ): ResolvedStateStyle {
        if (theme != null) {
            return theme.resolveStateStyle(
                mode = mode,
                parentSurface = parentSurface,
                nodeKind = nodeKind,
                boxRole = boxRole,
                tone = tone,
                requestedAppearance = appearance,
                requestedSurface = surface,
                runtime = runtime,
            )
        }
        return resolveFallback(
            mode = mode,
            parentSurface = parentSurface,
            nodeKind = nodeKind,
            boxRole = boxRole,
            tone = tone,
            appearance = appearance,
            surface = surface,
            runtime = runtime,
        )
    }

    private fun resolveFallback(
        mode: ThemeMode,
        parentSurface: ConcreteSurface,
        nodeKind: String,
        boxRole: BoxRole?,
        tone: ToneVariant,
        appearance: Appearance,
        surface: SurfaceRole,
        runtime: RuntimeState,
    ): ResolvedStateStyle {
        val kindNorm = nodeKind.trim().lowercase(Locale.ROOT)
        val concreteSurface =
            ConcreteSurface.fromWire(surface)
                ?: when {
                    kindNorm == "modal" -> ConcreteSurface.Overlay
                    kindNorm == "box" && boxRole != null ->
                        defaultFallbackBoxRules.firstOrNull { it.boxRole == boxRole }?.surface
                            ?: parentSurface
                    else -> parentSurface
                }
        val concreteAppearance =
            ConcreteAppearance.fromWire(appearance)
                ?: when {
                    kindNorm == "button" ->
                        if (tone == ToneVariant.Brand || tone == ToneVariant.Critical) {
                            ConcreteAppearance.Solid
                        } else {
                            ConcreteAppearance.Outline
                        }
                    kindNorm == "badge" || kindNorm == "callout" || kindNorm == "toast" ->
                        ConcreteAppearance.Subtle
                    kindNorm == "box" && boxRole == BoxRole.Section -> ConcreteAppearance.Outline
                    else -> ConcreteAppearance.Plain
                }

        val isDark = mode == ThemeMode.Dark
        val polarity = if (isDark) SurfacePolarity.DarkSurface else SurfacePolarity.LightSurface
        val surfaceBg = if (isDark) Rgba8(17, 24, 39) else Rgba8(255, 255, 255)
        val primaryInk = if (isDark) Rgba8(243, 244, 246) else Rgba8(19, 22, 28)
        val rule = if (isDark) Rgba8(55, 65, 81) else Rgba8(221, 224, 227)
        val focus = Rgba8(59, 107, 223)
        val selectionBg = if (isDark) Rgba8(30, 58, 138) else Rgba8(233, 240, 255)
        val selectionInk = if (isDark) Rgba8(191, 219, 254) else Rgba8(29, 78, 216)

        val (subBg, baseInk) =
            when (tone) {
                ToneVariant.Default -> surfaceBg to primaryInk
                ToneVariant.Subdued ->
                    rule to (if (isDark) Rgba8(156, 163, 175) else Rgba8(75, 85, 99))
                ToneVariant.Brand -> selectionBg to selectionInk
                ToneVariant.Success ->
                    (if (isDark) Rgba8(6, 78, 59) else Rgba8(209, 250, 229)) to
                        (if (isDark) Rgba8(110, 231, 183) else Rgba8(4, 120, 87))
                ToneVariant.Warning ->
                    (if (isDark) Rgba8(120, 53, 15) else Rgba8(254, 243, 199)) to
                        (if (isDark) Rgba8(252, 211, 77) else Rgba8(180, 83, 9))
                ToneVariant.Critical ->
                    (if (isDark) Rgba8(127, 29, 29) else Rgba8(254, 226, 226)) to
                        (if (isDark) Rgba8(252, 165, 165) else Rgba8(185, 28, 28))
                ToneVariant.Info ->
                    selectionBg to (if (isDark) Rgba8(147, 197, 253) else Rgba8(30, 64, 175))
            }

        var fill: ResolvedPaint = ResolvedPaint.Transparent
        var border: ResolvedPaint = ResolvedPaint.Transparent
        var ink = baseInk
        when (concreteAppearance) {
            ConcreteAppearance.Plain -> Unit
            ConcreteAppearance.Subtle -> {
                fill = ResolvedPaint.Solid(subBg)
                border = ResolvedPaint.Solid(rule)
            }
            ConcreteAppearance.Outline -> border = ResolvedPaint.Solid(baseInk)
            ConcreteAppearance.Solid -> {
                val solidBg =
                    if (tone == ToneVariant.Default || tone == ToneVariant.Subdued) {
                        primaryInk
                    } else {
                        baseInk
                    }
                fill = ResolvedPaint.Solid(solidBg)
                border = ResolvedPaint.Solid(solidBg)
                ink =
                    if (isDark && (tone == ToneVariant.Default || tone == ToneVariant.Subdued)) {
                        Rgba8(17, 24, 39)
                    } else {
                        Rgba8(255, 255, 255)
                    }
            }
        }

        var focusRing: Rgba8? = null
        var selectionIndicator: Rgba8? = null
        if (runtime.selection != SelectionState.Unselected) {
            fill = ResolvedPaint.Solid(selectionBg)
            ink = selectionInk
            selectionIndicator = selectionInk
            if (concreteAppearance != ConcreteAppearance.Plain) {
                border = ResolvedPaint.Solid(selectionInk)
            }
        }
        if (runtime.validation == ValidationState.Invalid) {
            val crit = if (isDark) Rgba8(252, 165, 165) else Rgba8(185, 28, 28)
            border = ResolvedPaint.Solid(crit)
            if (runtime.selection == SelectionState.Unselected) {
                ink = crit
                if (concreteAppearance != ConcreteAppearance.Plain) {
                    fill = ResolvedPaint.Solid(if (isDark) Rgba8(127, 29, 29) else Rgba8(254, 226, 226))
                }
            }
        }
        if (runtime.availability == AvailabilityState.Enabled && runtime.focus == FocusState.FocusVisible) {
            focusRing = focus
        }
        if (runtime.availability == AvailabilityState.Disabled) {
            focusRing = null
            if (runtime.selection == SelectionState.Unselected) {
                ink = Rgba8(107, 114, 128)
                if (concreteAppearance != ConcreteAppearance.Plain) {
                    fill = ResolvedPaint.Solid(if (isDark) Rgba8(31, 41, 55) else Rgba8(243, 244, 246))
                    border = ResolvedPaint.Solid(rule)
                }
            }
        }

        return ResolvedStateStyle(
            concreteSurface = concreteSurface,
            concreteAppearance = concreteAppearance,
            polarity = polarity,
            surfaceBg = surfaceBg,
            decorativeRule = rule,
            fill = fill,
            ink = ink,
            border = border,
            iconInk = ink,
            focusRing = focusRing,
            selectionIndicator = selectionIndicator,
        )
    }
}

/**
 * Install the Fuaran Material theme, scheme-matched [FuaranTonePalette], optional compiled §21.1
 * [ResolvedTheme], and initial root [ConcreteSurface.Canvas].
 */
@Composable
fun FuaranTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    resolvedTheme: ResolvedTheme? = null,
    content: @Composable () -> Unit,
) {
    val mode = if (darkTheme) ThemeMode.Dark else ThemeMode.Light
    val baseScheme = if (darkTheme) darkColorScheme() else lightColorScheme()
    val colorScheme =
        if (resolvedTheme == null) {
            baseScheme
        } else {
            val canvas = resolvedTheme.surfacePalette(mode, ConcreteSurface.Canvas)
            baseScheme.copy(
                background = canvas.baselines.surfaceBg.toComposeColor(),
                onBackground = canvas.baselines.primaryInk.toComposeColor(),
                surface = canvas.baselines.surfaceBg.toComposeColor(),
                onSurface = canvas.baselines.primaryInk.toComposeColor(),
                primary = canvas.tones.brand.solidBg.toComposeColor(),
                onPrimary = canvas.tones.brand.onSolid.toComposeColor(),
                outline = canvas.baselines.controlBorder.toComposeColor(),
            )
        }
    val tones = if (darkTheme) DarkTones else LightTones
    CompositionLocalProvider(
        LocalFuaranTones provides tones,
        LocalFuaranThemeMode provides mode,
        LocalFuaranResolvedTheme provides resolvedTheme,
        LocalFuaranSurface provides ConcreteSurface.Canvas,
    ) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}

/** Resolve the ambient [ResolvedStateStyle] for one UI node against [LocalFuaranSurface]. */
@Composable
fun resolveNodeStateStyle(
    nodeKind: String,
    boxRole: BoxRole? = null,
    style: SemanticStyle? = null,
    runtime: RuntimeState = RuntimeState.IDLE,
): ResolvedStateStyle {
    return FuaranStyleResolver.resolve(
        theme = LocalFuaranResolvedTheme.current,
        mode = LocalFuaranThemeMode.current,
        parentSurface = LocalFuaranSurface.current,
        nodeKind = nodeKind,
        boxRole = boxRole,
        tone = style?.tone ?: ToneVariant.Default,
        appearance = style?.appearance ?: Appearance.Auto,
        surface = style?.surface ?: SurfaceRole.Auto,
        runtime = runtime,
    )
}

/**
 * Resolve a node's [SemanticStyle] facet to the tone swatch + emphasis weight the render floor
 * applies. A node with no style facet falls back to the [ToneVariant.Default] tone at
 * [Emphasis.Normal] — the neutral surface.
 */
@Composable
fun resolveStyle(style: SemanticStyle?): ResolvedStyle {
    val tv = style?.tone ?: ToneVariant.Default
    val emphasis = style?.emphasis ?: Emphasis.Normal
    val weight = style?.weight ?: StyleWeight.Standard
    return ResolvedStyle(
        swatch = tone(tv),
        weight = emphasisWeight(emphasis),
        scale = emphasisScale(emphasis),
        pad = FuaranSpacing.pad(weight),
        gap = FuaranSpacing.gap(weight),
    )
}

/** The rendered projection of a [SemanticStyle] facet. */
data class ResolvedStyle(
    val swatch: ToneSwatch,
    val weight: FontWeight,
    val scale: Float,
    val pad: Dp,
    val gap: Dp,
)

/** Convenience: scale a base sp value by a [ResolvedStyle]'s type-scale multiplier. */
fun ResolvedStyle.sizeSp(base: Float) = (base * scale).sp
