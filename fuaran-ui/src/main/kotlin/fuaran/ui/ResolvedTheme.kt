// SPDX-License-Identifier: Apache-2.0
// Copyright Diametrical Ltd.
package fuaran.ui

import java.util.Locale

/**
 * Light or dark mode selector into [ResolvedTheme].
 */
enum class ThemeMode(val wireName: String, val slug: String) {
    Light("Light", "light"),
    Dark("Dark", "dark");

    companion object {
        fun tryParse(raw: String): ThemeMode? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "light" -> Light
                "dark" -> Dark
                else -> null
            }
    }
}

/**
 * Concrete structural surface resolved top-down (compact single-byte index carrier).
 */
enum class ConcreteSurface(val byteCode: Byte, val wireName: String, val slug: String) {
    Canvas(0, "Canvas", "canvas"),
    Region(1, "Region", "region"),
    Sunken(2, "Sunken", "sunken"),
    Chrome(3, "Chrome", "chrome"),
    Overlay(4, "Overlay", "overlay");

    fun toWire(): SurfaceRole =
        when (this) {
            Canvas -> SurfaceRole.Canvas
            Region -> SurfaceRole.Region
            Sunken -> SurfaceRole.Sunken
            Chrome -> SurfaceRole.Chrome
            Overlay -> SurfaceRole.Overlay
        }

    companion object {
        fun fromWire(role: SurfaceRole): ConcreteSurface? =
            when (role) {
                SurfaceRole.Auto -> null
                SurfaceRole.Canvas -> Canvas
                SurfaceRole.Region -> Region
                SurfaceRole.Sunken -> Sunken
                SurfaceRole.Chrome -> Chrome
                SurfaceRole.Overlay -> Overlay
            }

        fun tryParse(raw: String): ConcreteSurface? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "canvas" -> Canvas
                "region" -> Region
                "sunken" -> Sunken
                "chrome" -> Chrome
                "overlay" -> Overlay
                else -> null
            }
    }
}

/**
 * Concrete surface chrome appearance resolved from [Appearance].
 */
enum class ConcreteAppearance(val wireName: String) {
    Plain("Plain"),
    Subtle("Subtle"),
    Outline("Outline"),
    Solid("Solid");

    fun toWire(): Appearance =
        when (this) {
            Plain -> Appearance.Plain
            Subtle -> Appearance.Subtle
            Outline -> Appearance.Outline
            Solid -> Appearance.Solid
        }

    companion object {
        fun fromWire(app: Appearance): ConcreteAppearance? =
            when (app) {
                Appearance.Auto -> null
                Appearance.Plain -> Plain
                Appearance.Subtle -> Subtle
                Appearance.Outline -> Outline
                Appearance.Solid -> Solid
            }

        fun tryParse(raw: String): ConcreteAppearance? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "plain" -> Plain
                "subtle" -> Subtle
                "outline" -> Outline
                "solid" -> Solid
                else -> null
            }
    }
}

/**
 * Polarity of a concrete surface palette (e.g. a dark `Chrome` band inside a light theme).
 */
enum class SurfacePolarity(val wireName: String) {
    LightSurface("LightSurface"),
    DarkSurface("DarkSurface");

    companion object {
        fun tryParse(raw: String): SurfacePolarity? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "lightsurface", "light" -> LightSurface
                "darksurface", "dark" -> DarkSurface
                else -> null
            }
    }
}

/**
 * Exact 8-bit sRGBA colour decoded from `#rrggbb` or `#rrggbbaa`.
 */
data class Rgba8(val r: Int, val g: Int, val b: Int, val a: Int = 255) {
    init {
        require(r in 0..255 && g in 0..255 && b in 0..255 && a in 0..255) {
            "RGBA channels must stay within 0..255: ($r, $g, $b, $a)"
        }
    }

    val argbInt: Int
        get() = (a shl 24) or (r shl 16) or (g shl 8) or b

    val hexString: String
        get() =
            if (a == 255) {
                String.format(Locale.ROOT, "#%02x%02x%02x", r, g, b)
            } else {
                String.format(Locale.ROOT, "#%02x%02x%02x%02x", r, g, b, a)
            }

    companion object {
        fun parseHex(raw: String): Rgba8? {
            val s = raw.trim()
            if (!s.startsWith('#')) return null
            val hex = s.substring(1)
            if (hex.length != 6 && hex.length != 8) return null
            val r = hex.substring(0, 2).toIntOrNull(16) ?: return null
            val g = hex.substring(2, 4).toIntOrNull(16) ?: return null
            val b = hex.substring(4, 6).toIntOrNull(16) ?: return null
            val a = if (hex.length == 8) (hex.substring(6, 8).toIntOrNull(16) ?: return null) else 255
            return Rgba8(r, g, b, a)
        }
    }
}

/**
 * Fill or border paint emitted by [ResolvedTheme] lookup.
 */
sealed interface ResolvedPaint {
    data object Transparent : ResolvedPaint
    data class Solid(val color: Rgba8) : ResolvedPaint

    val isTransparent: Boolean
        get() = this is Transparent

    val rgbaOrNull: Rgba8?
        get() = (this as? Solid)?.color

    val wireString: String
        get() =
            when (this) {
                is Transparent -> "transparent"
                is Solid -> color.hexString
            }
}

// ─── 5-layer orthogonal runtime state ────────────────────────────────────────

enum class SelectionState(val wireName: String) {
    Unselected("Unselected"),
    Selected("Selected"),
    Active("Active");

    companion object {
        fun tryParse(raw: String): SelectionState? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "unselected", "none" -> Unselected
                "selected" -> Selected
                "active" -> Active
                else -> null
            }
    }
}

enum class ValidationState(val wireName: String) {
    Valid("Valid"),
    Invalid("Invalid");

    companion object {
        fun tryParse(raw: String): ValidationState? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "valid", "none" -> Valid
                "invalid" -> Invalid
                else -> null
            }
    }
}

enum class PointerState(val wireName: String) {
    Rest("Rest"),
    Hover("Hover"),
    Pressed("Pressed");

    companion object {
        fun tryParse(raw: String): PointerState? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "rest", "idle", "none" -> Rest
                "hover" -> Hover
                "pressed", "active" -> Pressed
                else -> null
            }
    }
}

enum class FocusState(val wireName: String) {
    Unfocused("Unfocused"),
    FocusVisible("FocusVisible");

    companion object {
        fun tryParse(raw: String): FocusState? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "unfocused", "none" -> Unfocused
                "focusvisible", "focused", "focus" -> FocusVisible
                else -> null
            }
    }
}

enum class AvailabilityState(val wireName: String) {
    Enabled("Enabled"),
    Disabled("Disabled");

    companion object {
        fun tryParse(raw: String): AvailabilityState? =
            when (raw.trim().lowercase(Locale.ROOT)) {
                "enabled" -> Enabled
                "disabled" -> Disabled
                else -> null
            }
    }
}

data class RuntimeState(
    val selection: SelectionState = SelectionState.Unselected,
    val validation: ValidationState = ValidationState.Valid,
    val pointer: PointerState = PointerState.Rest,
    val focus: FocusState = FocusState.Unfocused,
    val availability: AvailabilityState = AvailabilityState.Enabled,
) {
    companion object {
        val IDLE = RuntimeState()
    }
}

// ─── Palette records ─────────────────────────────────────────────────────────

data class SurfaceBaselines(
    val surfaceBg: Rgba8,
    val primaryInk: Rgba8,
    val secondaryInk: Rgba8,
    val mutedInk: Rgba8,
    val decorativeRule: Rgba8,
    val controlBorder: Rgba8,
    val focusRingColor: Rgba8,
    val selectionBg: Rgba8,
    val selectionInk: Rgba8,
    val selectionIndicator: Rgba8,
)

data class ResolvedToneIdle(
    val subtleBg: Rgba8,
    val subtleBorder: Rgba8,
    val fg: Rgba8,
    val outlineBorder: Rgba8,
    val solidBg: Rgba8,
    val onSolid: Rgba8,
)

data class ResolvedToneStates(
    val hoverSubtleBg: Rgba8,
    val activeSubtleBg: Rgba8,
    val hoverFg: Rgba8,
    val activeFg: Rgba8,
    val focusBorder: Rgba8,
    val hoverSolidBg: Rgba8,
    val activeSolidBg: Rgba8,
    val disabledBg: Rgba8,
    val disabledFg: Rgba8,
    val disabledBorder: Rgba8,
)

data class ResolvedAccent(
    val fg: Rgba8,
    val onSolid: Rgba8,
    val subtleBg: Rgba8,
    val solidBg: Rgba8,
    val outlineBorder: Rgba8,
    val graphical: Rgba8,
)

data class ResolvedCodeSyntax(
    val bg: Rgba8,
    val fg: Rgba8,
    val comment: Rgba8,
    val keyword: Rgba8,
    val string: Rgba8,
    val typeName: Rgba8,
    val number: Rgba8,
    val punctuation: Rgba8,
)

data class ToneTable<T>(
    val default: T,
    val subdued: T,
    val brand: T,
    val success: T,
    val warning: T,
    val critical: T,
    val info: T,
) {
    fun get(tone: ToneVariant): T =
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

data class SurfaceTable<T>(
    val canvas: T,
    val region: T,
    val sunken: T,
    val chrome: T,
    val overlay: T,
) {
    fun get(surface: ConcreteSurface): T =
        when (surface) {
            ConcreteSurface.Canvas -> canvas
            ConcreteSurface.Region -> region
            ConcreteSurface.Sunken -> sunken
            ConcreteSurface.Chrome -> chrome
            ConcreteSurface.Overlay -> overlay
        }
}

data class SurfacePalette(
    val polarity: SurfacePolarity,
    val baselines: SurfaceBaselines,
    val tones: ToneTable<ResolvedToneIdle>,
    val states: ToneTable<ResolvedToneStates>,
    val accent: ResolvedAccent,
)

data class ResolvedScaleTokens(
    val spacing: Map<String, String>,
    val radius: Map<String, String>,
    val fontScale: Map<String, String>,
    val fontWeight: Map<String, Double>,
    val lineHeight: Map<String, Double>,
    val borderWidth: String,
    val focusRingWidth: String,
    val focusRingOffset: String,
    val buttonPadX: String,
    val buttonPadY: String,
    val fontSans: String,
    val fontMono: String,
    val fontDisplay: String,
    val chartSeries: List<Rgba8>,
    val chartPositive: Rgba8,
    val chartNegative: Rgba8,
    val chartNeutral: Rgba8,
)

data class BoxSurfaceRule(val boxRole: BoxRole, val surface: ConcreteSurface)

data class AutoAppearanceRule(
    val nodeKind: String?,
    val boxRole: BoxRole?,
    val tone: ToneVariant?,
    val surface: ConcreteSurface?,
    val appearance: ConcreteAppearance,
)

data class ComponentStyleOverride(
    val nodeKind: String,
    val mode: ThemeMode?,
    val surface: ConcreteSurface?,
    val tone: ToneVariant?,
    val appearance: ConcreteAppearance?,
    val fill: Rgba8?,
    val ink: Rgba8?,
    val border: Rgba8?,
    val iconInk: Rgba8?,
)

data class ResolvedTypographyRole(
    val role: String,
    val fontSizeRem: Double,
    val fontWeight: Double,
    val lineHeight: Double,
    val trackingEm: Double,
)

data class ResolvedTypography(
    val baseSizePx: Double,
    val scaleRatio: Double,
    val roles: Map<String, ResolvedTypographyRole>,
)

data class ResolvedSpatial(
    val cornerRadiusPx: Double,
    val borderWeightPx: Double,
    val density: String,
    val separation: String,
)

data class ThemeMeta(
    val name: String? = null,
    val version: String? = null,
    val description: String? = null,
)

data class ResolvedElementStyle(
    val concreteSurface: ConcreteSurface,
    val concreteAppearance: ConcreteAppearance,
    val polarity: SurfacePolarity,
    val fill: ResolvedPaint,
    val ink: Rgba8,
    val border: ResolvedPaint,
    val iconInk: Rgba8,
)

data class ResolvedStateStyle(
    val concreteSurface: ConcreteSurface,
    val concreteAppearance: ConcreteAppearance,
    val polarity: SurfacePolarity,
    val surfaceBg: Rgba8,
    val decorativeRule: Rgba8,
    val fill: ResolvedPaint,
    val ink: Rgba8,
    val border: ResolvedPaint,
    val iconInk: Rgba8,
    val focusRing: Rgba8?,
    val selectionIndicator: Rgba8?,
)

/**
 * Compiled §21.1 `ResolvedTheme` providing deterministic O(1) lookup with
 * zero runtime OKLCH derivation and zero CSS parsing.
 */
data class ResolvedTheme(
    val meta: ThemeMeta,
    val designLanguageId: String,
    val designLanguageVersion: String,
    val chromaticDistribution: String,
    val tonalDepth: Double,
    val light: SurfaceTable<SurfacePalette>,
    val dark: SurfaceTable<SurfacePalette>,
    val scale: ResolvedScaleTokens,
    val lightCodeSyntax: ResolvedCodeSyntax?,
    val darkCodeSyntax: ResolvedCodeSyntax?,
    val legacyHoverBorders: ToneTable<Rgba8>,
    val legacyActiveBorders: ToneTable<Rgba8>,
    val sequentialRamp: List<Rgba8>,
    val divergingRamp: List<Rgba8>,
    val rampLabel: Rgba8,
    val buttonFontSize: String,
    val focusRingStyle: String,
    val tabPaddingY: String,
    val tabPaddingX: String,
    val tabIndicatorHeight: String,
    val breakpoints: Map<String, String>,
    val boxSurfaceRules: List<BoxSurfaceRule>,
    val appearanceRules: List<AutoAppearanceRule>,
    val defaultAppearance: ConcreteAppearance,
    val componentOverrides: List<ComponentStyleOverride>,
    val typography: ResolvedTypography?,
    val spatial: ResolvedSpatial?,
) {
    fun surfacePalette(mode: ThemeMode, surface: ConcreteSurface): SurfacePalette =
        when (mode) {
            ThemeMode.Light -> light.get(surface)
            ThemeMode.Dark -> dark.get(surface)
        }

    fun codeSyntax(mode: ThemeMode): ResolvedCodeSyntax? =
        when (mode) {
            ThemeMode.Light -> lightCodeSyntax
            ThemeMode.Dark -> darkCodeSyntax
        }

    fun resolveConcreteSurface(
        parentSurface: ConcreteSurface,
        nodeKind: String,
        boxRole: BoxRole?,
        requestedSurface: SurfaceRole,
    ): ConcreteSurface {
        ConcreteSurface.fromWire(requestedSurface)?.let { return it }
        val kindNorm = nodeKind.trim().lowercase(Locale.ROOT)
        if (kindNorm == "modal") return ConcreteSurface.Overlay
        if (kindNorm == "box" && boxRole != null) {
            boxSurfaceRules.firstOrNull { it.boxRole == boxRole }?.let { return it.surface }
        }
        return parentSurface
    }

    fun resolveConcreteAppearance(
        nodeKind: String,
        boxRole: BoxRole?,
        tone: ToneVariant,
        concreteSurface: ConcreteSurface,
        requestedAppearance: Appearance,
    ): ConcreteAppearance {
        ConcreteAppearance.fromWire(requestedAppearance)?.let { return it }
        val kindNorm = nodeKind.trim().lowercase(Locale.ROOT)
        for (rule in appearanceRules) {
            val kindOk =
                rule.nodeKind == null ||
                    rule.nodeKind == "*" ||
                    rule.nodeKind.trim().lowercase(Locale.ROOT) == kindNorm
            val roleOk = rule.boxRole == null || rule.boxRole == boxRole
            val toneOk = rule.tone == null || rule.tone == tone
            val surfOk = rule.surface == null || rule.surface == concreteSurface
            if (kindOk && roleOk && toneOk && surfOk) {
                return rule.appearance
            }
        }
        return defaultAppearance
    }

    fun resolveElementStyle(
        mode: ThemeMode,
        parentSurface: ConcreteSurface,
        nodeKind: String,
        boxRole: BoxRole?,
        tone: ToneVariant,
        requestedAppearance: Appearance,
        requestedSurface: SurfaceRole,
    ): ResolvedElementStyle {
        val concreteSurface =
            resolveConcreteSurface(parentSurface, nodeKind, boxRole, requestedSurface)
        val concreteAppearance =
            resolveConcreteAppearance(nodeKind, boxRole, tone, concreteSurface, requestedAppearance)
        val palette = surfacePalette(mode, concreteSurface)
        val toneIdle = palette.tones.get(tone)

        val baseFill: ResolvedPaint
        val baseBorder: ResolvedPaint
        val baseInk: Rgba8
        val baseIcon: Rgba8

        when (concreteAppearance) {
            ConcreteAppearance.Plain -> {
                baseFill = ResolvedPaint.Transparent
                baseBorder = ResolvedPaint.Transparent
                baseInk = toneIdle.fg
                baseIcon = toneIdle.fg
            }
            ConcreteAppearance.Subtle -> {
                baseFill = ResolvedPaint.Solid(toneIdle.subtleBg)
                baseBorder = ResolvedPaint.Solid(toneIdle.subtleBorder)
                baseInk = toneIdle.fg
                baseIcon = toneIdle.fg
            }
            ConcreteAppearance.Outline -> {
                baseFill = ResolvedPaint.Transparent
                baseBorder = ResolvedPaint.Solid(toneIdle.outlineBorder)
                baseInk = toneIdle.fg
                baseIcon = toneIdle.fg
            }
            ConcreteAppearance.Solid -> {
                baseFill = ResolvedPaint.Solid(toneIdle.solidBg)
                baseBorder = ResolvedPaint.Solid(toneIdle.solidBg)
                baseInk = toneIdle.onSolid
                baseIcon = toneIdle.onSolid
            }
        }

        val kindNorm = nodeKind.trim().lowercase(Locale.ROOT)
        val ov =
            componentOverrides.firstOrNull { candidate ->
                candidate.nodeKind.trim().lowercase(Locale.ROOT) == kindNorm &&
                    (candidate.mode == null || candidate.mode == mode) &&
                    (candidate.surface == null || candidate.surface == concreteSurface) &&
                    (candidate.tone == null || candidate.tone == tone) &&
                    (candidate.appearance == null || candidate.appearance == concreteAppearance)
            }

        return if (ov == null) {
            ResolvedElementStyle(
                concreteSurface = concreteSurface,
                concreteAppearance = concreteAppearance,
                polarity = palette.polarity,
                fill = baseFill,
                ink = baseInk,
                border = baseBorder,
                iconInk = baseIcon,
            )
        } else {
            ResolvedElementStyle(
                concreteSurface = concreteSurface,
                concreteAppearance = concreteAppearance,
                polarity = palette.polarity,
                fill = ov.fill?.let { ResolvedPaint.Solid(it) } ?: baseFill,
                ink = ov.ink ?: baseInk,
                border = ov.border?.let { ResolvedPaint.Solid(it) } ?: baseBorder,
                iconInk = ov.iconInk ?: ov.ink ?: baseIcon,
            )
        }
    }

    fun resolveStateStyle(
        mode: ThemeMode,
        parentSurface: ConcreteSurface,
        nodeKind: String,
        boxRole: BoxRole?,
        tone: ToneVariant,
        requestedAppearance: Appearance,
        requestedSurface: SurfaceRole,
        runtime: RuntimeState = RuntimeState.IDLE,
    ): ResolvedStateStyle {
        val base =
            resolveElementStyle(
                mode = mode,
                parentSurface = parentSurface,
                nodeKind = nodeKind,
                boxRole = boxRole,
                tone = tone,
                requestedAppearance = requestedAppearance,
                requestedSurface = requestedSurface,
            )
        val palette = surfacePalette(mode, base.concreteSurface)
        val baselines = palette.baselines
        val toneIdle = palette.tones.get(tone)
        val toneStates = palette.states.get(tone)
        val criticalIdle = palette.tones.get(ToneVariant.Critical)

        var fill = base.fill
        var ink = base.ink
        var border = base.border
        var iconInk = base.iconInk
        var selectionIndicator: Rgba8? = null
        var focusRing: Rgba8? = null

        // Layer 1: Selection
        if (runtime.selection != SelectionState.Unselected) {
            fill = ResolvedPaint.Solid(baselines.selectionBg)
            ink = baselines.selectionInk
            iconInk = baselines.selectionInk
            selectionIndicator = baselines.selectionIndicator
            if (base.concreteAppearance != ConcreteAppearance.Plain) {
                border = ResolvedPaint.Solid(baselines.selectionIndicator)
            }
        }

        // Layer 2: Validation
        if (runtime.validation == ValidationState.Invalid) {
            border = ResolvedPaint.Solid(criticalIdle.outlineBorder)
            if (runtime.selection == SelectionState.Unselected) {
                if (base.concreteAppearance != ConcreteAppearance.Plain) {
                    fill = ResolvedPaint.Solid(criticalIdle.subtleBg)
                }
                ink = criticalIdle.fg
                iconInk = criticalIdle.fg
            }
        }

        // Layer 3: Pointer
        if (runtime.availability == AvailabilityState.Enabled &&
            runtime.pointer != PointerState.Rest &&
            runtime.selection == SelectionState.Unselected &&
            runtime.validation == ValidationState.Valid
        ) {
            when (base.concreteAppearance) {
                ConcreteAppearance.Plain ->
                    when (runtime.pointer) {
                        PointerState.Hover -> {
                            fill = ResolvedPaint.Solid(toneStates.hoverSubtleBg)
                            ink = toneStates.hoverFg
                            iconInk = toneStates.hoverFg
                        }
                        PointerState.Pressed -> {
                            fill = ResolvedPaint.Solid(toneStates.activeSubtleBg)
                            ink = toneStates.activeFg
                            iconInk = toneStates.activeFg
                        }
                        PointerState.Rest -> Unit
                    }
                ConcreteAppearance.Subtle, ConcreteAppearance.Outline ->
                    when (runtime.pointer) {
                        PointerState.Hover -> {
                            fill = ResolvedPaint.Solid(toneStates.hoverSubtleBg)
                            border = ResolvedPaint.Solid(toneStates.hoverFg)
                            ink = toneStates.hoverFg
                            iconInk = toneStates.hoverFg
                        }
                        PointerState.Pressed -> {
                            fill = ResolvedPaint.Solid(toneStates.activeSubtleBg)
                            border = ResolvedPaint.Solid(toneStates.activeFg)
                            ink = toneStates.activeFg
                            iconInk = toneStates.activeFg
                        }
                        PointerState.Rest -> Unit
                    }
                ConcreteAppearance.Solid ->
                    when (runtime.pointer) {
                        PointerState.Hover -> {
                            fill = ResolvedPaint.Solid(toneStates.hoverSolidBg)
                            border = ResolvedPaint.Solid(toneStates.hoverSolidBg)
                            ink = toneIdle.onSolid
                            iconInk = toneIdle.onSolid
                        }
                        PointerState.Pressed -> {
                            fill = ResolvedPaint.Solid(toneStates.activeSolidBg)
                            border = ResolvedPaint.Solid(toneStates.activeSolidBg)
                            ink = toneIdle.onSolid
                            iconInk = toneIdle.onSolid
                        }
                        PointerState.Rest -> Unit
                    }
            }
        }

        // Layer 4: Focus
        if (runtime.availability == AvailabilityState.Enabled &&
            runtime.focus == FocusState.FocusVisible
        ) {
            focusRing = baselines.focusRingColor
        }

        // Layer 5: Availability
        if (runtime.availability == AvailabilityState.Disabled) {
            focusRing = null
            if (runtime.selection == SelectionState.Unselected) {
                ink = toneStates.disabledFg
                iconInk = toneStates.disabledFg
                if (base.concreteAppearance != ConcreteAppearance.Plain) {
                    fill = ResolvedPaint.Solid(toneStates.disabledBg)
                    border = ResolvedPaint.Solid(toneStates.disabledBorder)
                }
            }
        }

        return ResolvedStateStyle(
            concreteSurface = base.concreteSurface,
            concreteAppearance = base.concreteAppearance,
            polarity = base.polarity,
            surfaceBg = baselines.surfaceBg,
            decorativeRule = baselines.decorativeRule,
            fill = fill,
            ink = ink,
            border = border,
            iconInk = iconInk,
            focusRing = focusRing,
            selectionIndicator = selectionIndicator,
        )
    }

    fun resolveNodeStyle(
        mode: ThemeMode,
        parentSurface: ConcreteSurface,
        node: Node,
        runtime: RuntimeState = RuntimeState.IDLE,
    ): Pair<ResolvedStateStyle, ConcreteSurface> {
        val boxRole = (node.kind as? Box)?.role
        val style =
            resolveStateStyle(
                mode = mode,
                parentSurface = parentSurface,
                nodeKind = node.kind.discriminator(),
                boxRole = boxRole,
                tone = node.style?.tone ?: ToneVariant.Default,
                requestedAppearance = node.style?.appearance ?: Appearance.Auto,
                requestedSurface = node.style?.surface ?: SurfaceRole.Auto,
                runtime = runtime,
            )
        return style to style.concreteSurface
    }

    companion object {
        const val MAX_DOCUMENT_BYTES = 33_554_432

        fun tryDecode(json: String): ResolvedTheme {
            val byteLen = json.toByteArray(Charsets.UTF_8).size
            if (byteLen > MAX_DOCUMENT_BYTES) {
                throw FuaranDecodeException(
                    FuaranDecodeException.LIMIT_EXCEEDED,
                    "$",
                    "document exceeds WIRE_FORMAT.md §21.1 MAX_DOCUMENT_BYTES = $MAX_DOCUMENT_BYTES",
                )
            }
            val root =
                try {
                    Json.parse(json)
                } catch (e: JsonSyntaxException) {
                    throw FuaranDecodeException(
                        FuaranDecodeException.INVALID_JSON,
                        "$",
                        e.message ?: "invalid JSON",
                    )
                } catch (e: JsonLimitException) {
                    throw FuaranDecodeException(
                        FuaranDecodeException.LIMIT_EXCEEDED,
                        "$",
                        e.message ?: "resource limit exceeded",
                    )
                }
            return fromJson(root)
        }

        fun decodeOrNull(json: String): ResolvedTheme? =
            runCatching { tryDecode(json) }.getOrNull()

        fun fromJson(root: JsonValue): ResolvedTheme {
            val obj = asObj("$", root)
            obj["\$type"]?.takeIf { it !is JsonNull }?.let { tyVal ->
                val s = asStr("\$.\$type", tyVal)
                if (s != "ResolvedTheme") {
                    throw FuaranDecodeException(
                        FuaranDecodeException.WRONG_TYPE,
                        "\$.\$type",
                        "expected '\$type' = 'ResolvedTheme', got '$s'",
                    )
                }
            }

            val meta =
                obj["meta"]?.takeIf { it !is JsonNull }?.let { decodeMeta("\$.meta", it) }
                    ?: ThemeMeta()

            val designLanguageId = reqNonEmptyStr("$", "designLanguageId", obj)
            val designLanguageVersion = optStr("$", "designLanguageVersion", obj) ?: "1.0.0"
            val chromaticDistribution = optStr("$", "chromaticDistribution", obj) ?: "Balanced"
            val tonalDepth =
                obj["tonalDepth"]?.takeIf { it !is JsonNull }?.let { asDouble("\$.tonalDepth", it) }
                    ?: 0.5

            val light = decodeSurfaceTable("\$.light", reqField("$", "light", obj), ::decodePalette)
            val dark = decodeSurfaceTable("\$.dark", reqField("$", "dark", obj), ::decodePalette)
            val scale = decodeScale("\$.scale", reqField("$", "scale", obj))

            val lightCodeSyntax =
                obj["lightCodeSyntax"]?.takeIf { it !is JsonNull }?.let {
                    decodeCodeSyntax("\$.lightCodeSyntax", it)
                }
            val darkCodeSyntax =
                obj["darkCodeSyntax"]?.takeIf { it !is JsonNull }?.let {
                    decodeCodeSyntax("\$.darkCodeSyntax", it)
                }

            val legacyHoverBorders =
                decodeToneTable(
                    "\$.legacyHoverBorders",
                    reqField("$", "legacyHoverBorders", obj),
                    ::decodeHex,
                )
            val legacyActiveBorders =
                decodeToneTable(
                    "\$.legacyActiveBorders",
                    reqField("$", "legacyActiveBorders", obj),
                    ::decodeHex,
                )

            val sequentialRamp =
                decodeHexArray("\$.sequentialRampHex", reqField("$", "sequentialRampHex", obj))
            val divergingRamp =
                decodeHexArray("\$.divergingRampHex", reqField("$", "divergingRampHex", obj))
            val rampLabel = decodeHex("\$.rampLabelHex", reqField("$", "rampLabelHex", obj))

            val buttonFontSize = optStr("$", "buttonFontSize", obj) ?: "14px"
            val focusRingStyle = optStr("$", "focusRingStyle", obj) ?: "solid"
            val tabPaddingY = optStr("$", "tabPaddingY", obj) ?: "8px"
            val tabPaddingX = optStr("$", "tabPaddingX", obj) ?: "16px"
            val tabIndicatorHeight = optStr("$", "tabIndicatorHeight", obj) ?: "2px"

            val breakpoints =
                obj["breakpoints"]?.takeIf { it !is JsonNull }?.let {
                    decodeStrMap("\$.breakpoints", it)
                } ?: mapOf("sm" to "640px", "md" to "768px", "lg" to "1024px")

            val boxSurfaceRules =
                obj["boxSurfaceRules"]?.takeIf { it !is JsonNull }?.let {
                    decodeArray("\$.boxSurfaceRules", it, ::decodeBoxSurfaceRule)
                } ?: emptyList()

            val appearanceRules =
                obj["appearanceRules"]?.takeIf { it !is JsonNull }?.let {
                    decodeArray("\$.appearanceRules", it, ::decodeAutoAppearanceRule)
                } ?: emptyList()

            val defaultAppearance =
                obj["defaultAppearance"]?.takeIf { it !is JsonNull }?.let {
                    decodeConcreteAppearance("\$.defaultAppearance", it)
                } ?: ConcreteAppearance.Plain

            val componentOverrides =
                obj["componentOverrides"]?.takeIf { it !is JsonNull }?.let {
                    decodeArray("\$.componentOverrides", it, ::decodeComponentOverride)
                } ?: emptyList()

            val typography =
                obj["typography"]?.takeIf { it !is JsonNull }?.let {
                    decodeTypography("\$.typography", it)
                }
            val spatial =
                obj["spatial"]?.takeIf { it !is JsonNull }?.let { decodeSpatial("\$.spatial", it) }

            return ResolvedTheme(
                meta = meta,
                designLanguageId = designLanguageId,
                designLanguageVersion = designLanguageVersion,
                chromaticDistribution = chromaticDistribution,
                tonalDepth = tonalDepth,
                light = light,
                dark = dark,
                scale = scale,
                lightCodeSyntax = lightCodeSyntax,
                darkCodeSyntax = darkCodeSyntax,
                legacyHoverBorders = legacyHoverBorders,
                legacyActiveBorders = legacyActiveBorders,
                sequentialRamp = sequentialRamp,
                divergingRamp = divergingRamp,
                rampLabel = rampLabel,
                buttonFontSize = buttonFontSize,
                focusRingStyle = focusRingStyle,
                tabPaddingY = tabPaddingY,
                tabPaddingX = tabPaddingX,
                tabIndicatorHeight = tabIndicatorHeight,
                breakpoints = breakpoints,
                boxSurfaceRules = boxSurfaceRules,
                appearanceRules = appearanceRules,
                defaultAppearance = defaultAppearance,
                componentOverrides = componentOverrides,
                typography = typography,
                spatial = spatial,
            )
        }
    }
}

// ─── JSON decoding helpers ───────────────────────────────────────────────────

private fun childPath(parent: String, key: String): String = "$parent.$key"

private fun reqField(path: String, key: String, obj: JsonObject): JsonValue =
    obj[key]
        ?: throw FuaranDecodeException(
            FuaranDecodeException.MISSING_FIELD,
            childPath(path, key),
            "missing required field '$key'",
        )

private fun asObj(path: String, v: JsonValue): JsonObject =
    v as? JsonObject
        ?: throw FuaranDecodeException(
            FuaranDecodeException.WRONG_TYPE,
            path,
            "expected JSON object",
        )

private fun asArr(path: String, v: JsonValue): List<JsonValue> =
    (v as? JsonArray)?.items
        ?: throw FuaranDecodeException(
            FuaranDecodeException.WRONG_TYPE,
            path,
            "expected JSON array",
        )

private fun asStr(path: String, v: JsonValue): String =
    (v as? JsonString)?.value
        ?: throw FuaranDecodeException(
            FuaranDecodeException.WRONG_TYPE,
            path,
            "expected JSON string",
        )

private fun asDouble(path: String, v: JsonValue): Double {
    val num =
        v as? JsonNumber
            ?: throw FuaranDecodeException(
                FuaranDecodeException.WRONG_TYPE,
                path,
                "expected JSON number",
            )
    val d = num.toDouble()
    if (!d.isFinite()) {
        throw FuaranDecodeException(
            FuaranDecodeException.WRONG_TYPE,
            path,
            "expected finite JSON number",
        )
    }
    return d
}

private fun reqStr(path: String, key: String, obj: JsonObject): String =
    asStr(childPath(path, key), reqField(path, key, obj))

private fun reqNonEmptyStr(path: String, key: String, obj: JsonObject): String {
    val cp = childPath(path, key)
    val s = asStr(cp, reqField(path, key, obj))
    if (s.trim().isEmpty()) {
        throw FuaranDecodeException(
            FuaranDecodeException.WRONG_TYPE,
            cp,
            "'$key' must be non-empty",
        )
    }
    return s
}

private fun optStr(path: String, key: String, obj: JsonObject): String? {
    val v = obj[key] ?: return null
    if (v is JsonNull) return null
    return asStr(childPath(path, key), v)
}

private fun optNonEmptyStr(path: String, key: String, obj: JsonObject): String? {
    val v = obj[key] ?: return null
    if (v is JsonNull) return null
    val cp = childPath(path, key)
    val s = asStr(cp, v)
    if (s.trim().isEmpty()) {
        throw FuaranDecodeException(
            FuaranDecodeException.WRONG_TYPE,
            cp,
            "'$key' must be non-empty when present",
        )
    }
    return s
}

private fun decodeHex(path: String, v: JsonValue): Rgba8 {
    val s = asStr(path, v)
    return Rgba8.parseHex(s)
        ?: throw FuaranDecodeException(
            FuaranDecodeException.WRONG_TYPE,
            path,
            "expected #rrggbb or #rrggbbaa hex colour, got '$s'",
        )
}

private fun reqHex(path: String, key: String, obj: JsonObject): Rgba8 =
    decodeHex(childPath(path, key), reqField(path, key, obj))

private fun optHex(path: String, key: String, obj: JsonObject): Rgba8? {
    val v = obj[key] ?: return null
    if (v is JsonNull) return null
    return decodeHex(childPath(path, key), v)
}

private fun decodeHexArray(path: String, v: JsonValue): List<Rgba8> =
    asArr(path, v).mapIndexed { idx, item -> decodeHex("$path[$idx]", item) }

private fun <T> decodeArray(path: String, v: JsonValue, elem: (String, JsonValue) -> T): List<T> =
    asArr(path, v).mapIndexed { idx, item -> elem("$path[$idx]", item) }

private fun decodeStrMap(path: String, v: JsonValue): Map<String, String> =
    asObj(path, v).members.mapValues { (k, val_) -> asStr(childPath(path, k), val_) }

private fun decodeDoubleMap(path: String, v: JsonValue): Map<String, Double> =
    asObj(path, v).members.mapValues { (k, val_) -> asDouble(childPath(path, k), val_) }

private fun decodeMeta(path: String, v: JsonValue): ThemeMeta {
    val f = asObj(path, v)
    return ThemeMeta(
        name = optStr(path, "name", f),
        version = optStr(path, "version", f),
        description = optStr(path, "description", f),
    )
}

private fun <T> decodeSurfaceTable(
    path: String,
    v: JsonValue,
    decodeVal: (String, JsonValue) -> T,
): SurfaceTable<T> {
    val f = asObj(path, v)
    return SurfaceTable(
        canvas = decodeVal(childPath(path, "canvas"), reqField(path, "canvas", f)),
        region = decodeVal(childPath(path, "region"), reqField(path, "region", f)),
        sunken = decodeVal(childPath(path, "sunken"), reqField(path, "sunken", f)),
        chrome = decodeVal(childPath(path, "chrome"), reqField(path, "chrome", f)),
        overlay = decodeVal(childPath(path, "overlay"), reqField(path, "overlay", f)),
    )
}

private fun <T> decodeToneTable(
    path: String,
    v: JsonValue,
    decodeVal: (String, JsonValue) -> T,
): ToneTable<T> {
    val f = asObj(path, v)
    return ToneTable(
        default = decodeVal(childPath(path, "default"), reqField(path, "default", f)),
        subdued = decodeVal(childPath(path, "subdued"), reqField(path, "subdued", f)),
        brand = decodeVal(childPath(path, "brand"), reqField(path, "brand", f)),
        success = decodeVal(childPath(path, "success"), reqField(path, "success", f)),
        warning = decodeVal(childPath(path, "warning"), reqField(path, "warning", f)),
        critical = decodeVal(childPath(path, "critical"), reqField(path, "critical", f)),
        info = decodeVal(childPath(path, "info"), reqField(path, "info", f)),
    )
}

private fun decodePalette(path: String, v: JsonValue): SurfacePalette {
    val f = asObj(path, v)
    val polarity =
        f["polarity"]?.takeIf { it !is JsonNull }?.let { pv ->
            val s = asStr(childPath(path, "polarity"), pv)
            SurfacePolarity.tryParse(s)
                ?: throw FuaranDecodeException(
                    FuaranDecodeException.UNKNOWN_DU_CASE,
                    childPath(path, "polarity"),
                    "unknown SurfacePolarity '$s'",
                )
        } ?: SurfacePolarity.LightSurface
    val baselines = decodeBaselines(childPath(path, "baselines"), reqField(path, "baselines", f))
    val tones = decodeToneTable(childPath(path, "tones"), reqField(path, "tones", f), ::decodeToneIdle)
    val states =
        decodeToneTable(childPath(path, "states"), reqField(path, "states", f), ::decodeToneStates)
    val accent =
        f["accent"]?.takeIf { it !is JsonNull }?.let { decodeAccent(childPath(path, "accent"), it) }
            ?: ResolvedAccent(
                fg = tones.brand.fg,
                onSolid = tones.brand.onSolid,
                subtleBg = tones.brand.subtleBg,
                solidBg = tones.brand.solidBg,
                outlineBorder = tones.brand.outlineBorder,
                graphical = tones.brand.solidBg,
            )
    return SurfacePalette(
        polarity = polarity,
        baselines = baselines,
        tones = tones,
        states = states,
        accent = accent,
    )
}

private fun decodeBaselines(path: String, v: JsonValue): SurfaceBaselines {
    val f = asObj(path, v)
    return SurfaceBaselines(
        surfaceBg = reqHex(path, "surfaceBg", f),
        primaryInk = reqHex(path, "primaryInk", f),
        secondaryInk = reqHex(path, "secondaryInk", f),
        mutedInk = reqHex(path, "mutedInk", f),
        decorativeRule = reqHex(path, "decorativeRule", f),
        controlBorder = reqHex(path, "controlBorder", f),
        focusRingColor = reqHex(path, "focusRingColor", f),
        selectionBg = reqHex(path, "selectionBg", f),
        selectionInk = reqHex(path, "selectionInk", f),
        selectionIndicator = reqHex(path, "selectionIndicator", f),
    )
}

private fun decodeToneIdle(path: String, v: JsonValue): ResolvedToneIdle {
    val f = asObj(path, v)
    return ResolvedToneIdle(
        subtleBg = reqHex(path, "subtleBg", f),
        subtleBorder = reqHex(path, "subtleBorder", f),
        fg = reqHex(path, "fg", f),
        outlineBorder = reqHex(path, "outlineBorder", f),
        solidBg = reqHex(path, "solidBg", f),
        onSolid = reqHex(path, "onSolid", f),
    )
}

private fun decodeToneStates(path: String, v: JsonValue): ResolvedToneStates {
    val f = asObj(path, v)
    return ResolvedToneStates(
        hoverSubtleBg = reqHex(path, "hoverSubtleBg", f),
        activeSubtleBg = reqHex(path, "activeSubtleBg", f),
        hoverFg = reqHex(path, "hoverFg", f),
        activeFg = reqHex(path, "activeFg", f),
        focusBorder = reqHex(path, "focusBorder", f),
        hoverSolidBg = reqHex(path, "hoverSolidBg", f),
        activeSolidBg = reqHex(path, "activeSolidBg", f),
        disabledBg = reqHex(path, "disabledBg", f),
        disabledFg = reqHex(path, "disabledFg", f),
        disabledBorder = reqHex(path, "disabledBorder", f),
    )
}

private fun decodeAccent(path: String, v: JsonValue): ResolvedAccent {
    val f = asObj(path, v)
    return ResolvedAccent(
        fg = reqHex(path, "fg", f),
        onSolid = reqHex(path, "onSolid", f),
        subtleBg = reqHex(path, "subtleBg", f),
        solidBg = reqHex(path, "solidBg", f),
        outlineBorder = reqHex(path, "outlineBorder", f),
        graphical = reqHex(path, "graphical", f),
    )
}

private fun decodeCodeSyntax(path: String, v: JsonValue): ResolvedCodeSyntax {
    val f = asObj(path, v)
    return ResolvedCodeSyntax(
        bg = reqHex(path, "bg", f),
        fg = reqHex(path, "fg", f),
        comment = reqHex(path, "comment", f),
        keyword = reqHex(path, "keyword", f),
        string = reqHex(path, "string", f),
        typeName = reqHex(path, "type", f),
        number = reqHex(path, "number", f),
        punctuation = reqHex(path, "punctuation", f),
    )
}

private fun decodeScale(path: String, v: JsonValue): ResolvedScaleTokens {
    val f = asObj(path, v)
    return ResolvedScaleTokens(
        spacing = decodeStrMap(childPath(path, "spacing"), reqField(path, "spacing", f)),
        radius = decodeStrMap(childPath(path, "radius"), reqField(path, "radius", f)),
        fontScale = decodeStrMap(childPath(path, "fontScale"), reqField(path, "fontScale", f)),
        fontWeight = decodeDoubleMap(childPath(path, "fontWeight"), reqField(path, "fontWeight", f)),
        lineHeight = decodeDoubleMap(childPath(path, "lineHeight"), reqField(path, "lineHeight", f)),
        borderWidth = reqStr(path, "borderWidth", f),
        focusRingWidth = reqStr(path, "focusRingWidth", f),
        focusRingOffset = reqStr(path, "focusRingOffset", f),
        buttonPadX = reqStr(path, "buttonPadX", f),
        buttonPadY = reqStr(path, "buttonPadY", f),
        fontSans = reqStr(path, "fontSans", f),
        fontMono = reqStr(path, "fontMono", f),
        fontDisplay = reqStr(path, "fontDisplay", f),
        chartSeries = decodeHexArray(childPath(path, "chartSeriesHex"), reqField(path, "chartSeriesHex", f)),
        chartPositive = reqHex(path, "chartPositiveHex", f),
        chartNegative = reqHex(path, "chartNegativeHex", f),
        chartNeutral = reqHex(path, "chartNeutralHex", f),
    )
}

private fun decodeThemeMode(path: String, v: JsonValue): ThemeMode {
    val s = asStr(path, v)
    return ThemeMode.tryParse(s)
        ?: throw FuaranDecodeException(
            FuaranDecodeException.UNKNOWN_DU_CASE,
            path,
            "unknown ThemeMode '$s'",
        )
}

private fun decodeConcreteSurface(path: String, v: JsonValue): ConcreteSurface {
    val s = asStr(path, v)
    return ConcreteSurface.tryParse(s)
        ?: throw FuaranDecodeException(
            FuaranDecodeException.UNKNOWN_DU_CASE,
            path,
            "unknown ConcreteSurface '$s'",
        )
}

private fun decodeConcreteAppearance(path: String, v: JsonValue): ConcreteAppearance {
    val s = asStr(path, v)
    return ConcreteAppearance.tryParse(s)
        ?: throw FuaranDecodeException(
            FuaranDecodeException.UNKNOWN_DU_CASE,
            path,
            "unknown ConcreteAppearance '$s'",
        )
}

private fun decodeBoxRole(path: String, v: JsonValue): BoxRole {
    val s = asStr(path, v)
    return when (s.trim().lowercase(Locale.ROOT)) {
        "group" -> BoxRole.Group
        "section" -> BoxRole.Section
        "main" -> BoxRole.Main
        "navigation" -> BoxRole.Navigation
        "aside" -> BoxRole.Aside
        "header" -> BoxRole.Header
        "footer" -> BoxRole.Footer
        else ->
            throw FuaranDecodeException(
                FuaranDecodeException.UNKNOWN_DU_CASE,
                path,
                "unknown BoxRole '$s'",
            )
    }
}

private fun decodeToneVariant(path: String, v: JsonValue): ToneVariant {
    val s = asStr(path, v)
    return when (s.trim().lowercase(Locale.ROOT)) {
        "default" -> ToneVariant.Default
        "subdued" -> ToneVariant.Subdued
        "brand" -> ToneVariant.Brand
        "success" -> ToneVariant.Success
        "warning" -> ToneVariant.Warning
        "critical" -> ToneVariant.Critical
        "info" -> ToneVariant.Info
        else ->
            throw FuaranDecodeException(
                FuaranDecodeException.UNKNOWN_DU_CASE,
                path,
                "unknown ToneVariant '$s'",
            )
    }
}

private fun decodeBoxSurfaceRule(path: String, v: JsonValue): BoxSurfaceRule {
    val f = asObj(path, v)
    return BoxSurfaceRule(
        boxRole = decodeBoxRole(childPath(path, "boxRole"), reqField(path, "boxRole", f)),
        surface = decodeConcreteSurface(childPath(path, "surface"), reqField(path, "surface", f)),
    )
}

private fun decodeAutoAppearanceRule(path: String, v: JsonValue): AutoAppearanceRule {
    val f = asObj(path, v)
    val nodeKind = optNonEmptyStr(path, "nodeKind", f)
    val boxRole =
        f["boxRole"]?.takeIf { it !is JsonNull }?.let { decodeBoxRole(childPath(path, "boxRole"), it) }
    val tone =
        f["tone"]?.takeIf { it !is JsonNull }?.let { decodeToneVariant(childPath(path, "tone"), it) }
    val surface =
        f["surface"]?.takeIf { it !is JsonNull }?.let {
            decodeConcreteSurface(childPath(path, "surface"), it)
        }
    val appearance =
        decodeConcreteAppearance(childPath(path, "appearance"), reqField(path, "appearance", f))
    return AutoAppearanceRule(
        nodeKind = nodeKind,
        boxRole = boxRole,
        tone = tone,
        surface = surface,
        appearance = appearance,
    )
}

private fun decodeComponentOverride(path: String, v: JsonValue): ComponentStyleOverride {
    val f = asObj(path, v)
    val nodeKind = reqNonEmptyStr(path, "nodeKind", f)
    val mode =
        f["mode"]?.takeIf { it !is JsonNull }?.let { decodeThemeMode(childPath(path, "mode"), it) }
    val surface =
        f["surface"]?.takeIf { it !is JsonNull }?.let {
            decodeConcreteSurface(childPath(path, "surface"), it)
        }
    val tone =
        f["tone"]?.takeIf { it !is JsonNull }?.let { decodeToneVariant(childPath(path, "tone"), it) }
    val appearance =
        f["appearance"]?.takeIf { it !is JsonNull }?.let {
            decodeConcreteAppearance(childPath(path, "appearance"), it)
        }
    return ComponentStyleOverride(
        nodeKind = nodeKind,
        mode = mode,
        surface = surface,
        tone = tone,
        appearance = appearance,
        fill = optHex(path, "fillHex", f),
        ink = optHex(path, "inkHex", f),
        border = optHex(path, "borderHex", f),
        iconInk = optHex(path, "iconInkHex", f),
    )
}

private fun decodeTypography(path: String, v: JsonValue): ResolvedTypography {
    val f = asObj(path, v)
    val baseSizePx =
        f["baseSizePx"]?.takeIf { it !is JsonNull }?.let { asDouble(childPath(path, "baseSizePx"), it) }
            ?: 14.0
    val scaleRatio =
        f["scaleRatio"]?.takeIf { it !is JsonNull }?.let { asDouble(childPath(path, "scaleRatio"), it) }
            ?: 1.2
    val roles = linkedMapOf<String, ResolvedTypographyRole>()
    val rv = f["roles"]
    if (rv != null && rv !is JsonNull) {
        val rpath = childPath(path, "roles")
        asArr(rpath, rv).forEachIndexed { idx, item ->
            val ipath = "$rpath[$idx]"
            val rf = asObj(ipath, item)
            val role = reqNonEmptyStr(ipath, "role", rf)
            val fontSizeRem =
                rf["fontSizeRem"]?.takeIf { it !is JsonNull }?.let {
                    asDouble(childPath(ipath, "fontSizeRem"), it)
                } ?: 1.0
            val fontWeight =
                rf["fontWeight"]?.takeIf { it !is JsonNull }?.let {
                    asDouble(childPath(ipath, "fontWeight"), it)
                } ?: 400.0
            val lineHeight =
                rf["lineHeight"]?.takeIf { it !is JsonNull }?.let {
                    asDouble(childPath(ipath, "lineHeight"), it)
                } ?: 1.5
            val trackingEm =
                rf["trackingEm"]?.takeIf { it !is JsonNull }?.let {
                    asDouble(childPath(ipath, "trackingEm"), it)
                } ?: 0.0
            roles[role] =
                ResolvedTypographyRole(
                    role = role,
                    fontSizeRem = fontSizeRem,
                    fontWeight = fontWeight,
                    lineHeight = lineHeight,
                    trackingEm = trackingEm,
                )
        }
    }
    return ResolvedTypography(baseSizePx = baseSizePx, scaleRatio = scaleRatio, roles = roles)
}

private fun decodeSpatial(path: String, v: JsonValue): ResolvedSpatial {
    val f = asObj(path, v)
    val cornerRadiusPx =
        f["cornerRadiusPx"]?.takeIf { it !is JsonNull }?.let {
            asDouble(childPath(path, "cornerRadiusPx"), it)
        } ?: 6.0
    val borderWeightPx =
        f["borderWeightPx"]?.takeIf { it !is JsonNull }?.let {
            asDouble(childPath(path, "borderWeightPx"), it)
        } ?: 1.0
    val density = optStr(path, "density", f) ?: "Standard"
    val separation = optStr(path, "separation", f) ?: "Borders"
    return ResolvedSpatial(
        cornerRadiusPx = cornerRadiusPx,
        borderWeightPx = borderWeightPx,
        density = density,
        separation = separation,
    )
}
