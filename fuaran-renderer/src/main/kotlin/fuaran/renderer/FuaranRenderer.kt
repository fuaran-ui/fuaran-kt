// SPDX-License-Identifier: Apache-2.0
// Copyright Diametrical Ltd.
package fuaran.renderer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box as CBox
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fuaran.ui.Appearance
import fuaran.ui.Audio
import fuaran.ui.AutoLayout
import fuaran.ui.Badge
import fuaran.ui.Box
import fuaran.ui.BoxLayout
import fuaran.ui.BoxRole
import fuaran.ui.Button
import fuaran.ui.ButtonCell
import fuaran.ui.ButtonGroupCell
import fuaran.ui.Callout
import fuaran.ui.Chart
import fuaran.ui.CheckboxCell
import fuaran.ui.CheckboxField
import fuaran.ui.ChoiceField
import fuaran.ui.CodeBlock
import fuaran.ui.ColorField
import fuaran.ui.ComboboxField
import fuaran.ui.CurveField
import fuaran.ui.Custom
import fuaran.ui.CustomCell
import fuaran.ui.DataGrid
import fuaran.ui.DateCell
import fuaran.ui.DateTimeField
import fuaran.ui.DateTimeRangeField
import fuaran.ui.Disclosure
import fuaran.ui.Divider
import fuaran.ui.Drawing
import fuaran.ui.EditableCell
import fuaran.ui.Embed
import fuaran.ui.EmbedPermission
import fuaran.ui.Emphasis
import fuaran.ui.ErrorBoundary
import fuaran.ui.Fact
import fuaran.ui.FileUpload
import fuaran.ui.Filters
import fuaran.ui.FlexLayout
import fuaran.ui.Form
import fuaran.ui.FormField
import fuaran.ui.FormFieldKind
import fuaran.ui.FragmentDecl
import fuaran.ui.FragmentRef
import fuaran.ui.GridColumn
import fuaran.ui.GridLayout
import fuaran.ui.Heading
import fuaran.ui.Icon
import fuaran.ui.IconSize
import fuaran.ui.Image
import fuaran.ui.ImageAspect
import fuaran.ui.JsonValue
import fuaran.ui.LabelShape
import fuaran.ui.LabelValueRow
import fuaran.ui.Link
import fuaran.ui.LinkCell
import fuaran.ui.ListNode
import fuaran.ui.MapNode
import fuaran.ui.Markdown
import fuaran.ui.MasonryLayout
import fuaran.ui.MatchCondition
import fuaran.ui.Math
import fuaran.ui.Media
import fuaran.ui.Metric
import fuaran.ui.Modal
import fuaran.ui.Mount
import fuaran.ui.Node
import fuaran.ui.NodeKind
import fuaran.ui.NumberField
import fuaran.ui.NumericCell
import fuaran.ui.Orientation
import fuaran.ui.PillCell
import fuaran.ui.Progress
import fuaran.ui.ProgressCell
import fuaran.ui.RangeField
import fuaran.ui.RangedNumberField
import fuaran.ui.RatingField
import fuaran.ui.AvailabilityState
import fuaran.ui.ConcreteAppearance
import fuaran.ui.ConcreteSurface
import fuaran.ui.FocusState
import fuaran.ui.PointerState
import fuaran.ui.ResolvedPaint
import fuaran.ui.ResolvedRows
import fuaran.ui.RuntimeState
import fuaran.ui.ScrollArea
import fuaran.ui.SegmentedChoiceField
import fuaran.ui.Select
import fuaran.ui.SelectionState
import fuaran.ui.SemanticStyle
import fuaran.ui.Skeleton
import fuaran.ui.SliderField
import fuaran.ui.Sparkline
import fuaran.ui.SplitPanel
import fuaran.ui.Stepper
import fuaran.ui.SummaryList
import fuaran.ui.SurfaceRole
import fuaran.ui.Switch
import fuaran.ui.Tabs
import fuaran.ui.Text as TextNode
import fuaran.ui.TextAreaField
import fuaran.ui.TextCell
import fuaran.ui.TextField
import fuaran.ui.Toast
import fuaran.ui.ToggleField
import fuaran.ui.TokensField
import fuaran.ui.ToneVariant
import fuaran.ui.TonedPillCell
import fuaran.ui.TrackKind
import fuaran.ui.Tree
import fuaran.ui.TreeItem
import fuaran.ui.Video
import fuaran.ui.WhenCondition
import fuaran.ui.discriminator

// --------------------------------------------------------------------------- //
// Public entry — the else-free exhaustive dispatch spine
// --------------------------------------------------------------------------- //

/**
 * Render a decoded [Node] as Jetpack Compose. A **pure projection** of the sealed model — no
 * wire-JSON parsing happens here (decode ran first, in `:fuaran-ui`). The `when` over the sealed
 * [NodeKind] is **exhaustive with no `else`**, so a new wire kind is a compile error until its arm
 * lands (the render-floor twin of Phase 542's decode spine).
 *
 * The node's **accessibility projection** is applied here and nowhere else. A Compose surface has no
 * wrapper composable, so [RenderNodeKind] emits exactly what the kind arm renders — the node's
 * semantic element — and the projection lands on it at this single site, which is the reference
 * host's placement rule (`../fuaran-dotnet/docs/DECISIONS.md` D4) in the only shape this platform
 * offers. See `Accessibility.kt`. A node with no projectable trait is emitted through the unwrapped
 * path, so the render for the shared corpus (no fixture of which carries the trait) is unchanged.
 */
@Composable
fun FuaranNode(node: Node, ctx: BindingContext = BindingContext.Empty) {
    LocalRenderCoverage.current?.count(node.kind.discriminator())
    // The NODE overload, not the trait one: it covers the whole announcement surface, so the
    // §3.1 `tooltip` beside `accessibility` on the envelope is reported in the drop set rather
    // than vanishing. Neither overload RENDERS a drop, so the composition is unchanged.
    val a11y = accessibilityProjection(node, ctx)
    if (a11y.isEmpty) {
        RenderNodeKind(node, ctx)
    } else {
        // A semantics-bearing container is the only way to attach semantics to a composable that
        // does not itself take a Modifier. It adds no visual chrome and — because it is reached only
        // when the node carries a projectable trait — it is off the path for every other node.
        CBox(Modifier.fuaranAccessibility(a11y)) { RenderNodeKind(node, ctx) }
    }
}

/** The kind dispatch: the `when` over the sealed [NodeKind], exhaustive with no `else`. */
@Composable
private fun RenderNodeKind(node: Node, ctx: BindingContext) {
    when (val k = node.kind) {
        // Layout
        is Box -> RenderBox(k, node.style, ctx)
        is Divider -> RenderDivider(k, node.style, ctx)
        is SplitPanel -> RenderSplitPanel(k, ctx)
        is Tabs -> RenderTabs(k, node.style, ctx)
        is Stepper -> RenderStepper(k, ctx)
        is SummaryList -> RenderSummaryList(k, ctx)
        is Disclosure -> RenderDisclosure(k, ctx)
        is Modal -> RenderModal(k, node.style, ctx)
        is ScrollArea -> RenderScrollArea(k, ctx)
        is Mount -> InfoCard("Mount", k.scopeId + " · " + k.capabilities.joinToString(","))
        is Switch -> RenderSwitch(k, ctx)
        // Display
        is Heading -> RenderHeading(k, node.style, ctx)
        is TextNode -> RenderTextNode(k, node.style, ctx)
        is Markdown -> RenderMarkdownText(k, node.style, ctx)
        is Metric -> RenderMetric(k, node.style, ctx)
        is Badge -> RenderBadge(k, node.style, ctx)
        is Sparkline -> RenderSparkline()
        is Callout -> RenderCallout(k, node.style, ctx)
        is Progress -> RenderProgress(k, node.style, ctx)
        is Skeleton -> RenderSkeleton(k)
        is LabelValueRow -> RenderLabelValueRow(k, node.style, ctx)
        is Fact -> RenderFact(k, node.style, ctx)
        is Icon -> RenderIcon(k, node.style, ctx)
        is Link -> RenderLink(k, node.style, ctx)
        is Image -> RenderImage(k, ctx)
        is Media -> RenderMedia(k, ctx)
        is Embed -> RenderEmbed(k, ctx)
        is Tree -> RenderTree(k, ctx)
        is ListNode -> RenderList(k, ctx)
        is Toast -> RenderToast(k, node.style, ctx)
        is CodeBlock -> RenderCodeBlock(k)
        is Math -> Text(k.source, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(2.dp))
        is Drawing -> RenderDrawing(k, ctx)
        // Input
        is Form -> RenderForm(k, ctx)
        is Button -> RenderButton(k, node.style, ctx)
        is FileUpload -> RenderFileUpload(k, ctx)
        is Select -> RenderSelect(k, ctx)
        is Filters -> RenderFilters(k, ctx)
        // Visualisation
        is DataGrid -> RenderDataGrid(k, node.id, ctx)
        is Chart -> RenderChart(k, ctx)
        is MapNode -> InfoCard("Map", "lat ${k.centreLatitude}, lng ${k.centreLongitude} · z${k.zoom}")
        // Structural
        is Custom -> InfoCard("Custom", k.moduleId + "/" + k.componentId)
        // The `fallback` subtree is decoded and carried, and NOTHING ON ANY HOST RENDERS IT — the
        // reference renderer takes the child too. Worth stating rather than leaving as an
        // apparently arbitrary arm, because the obvious repair is wrong in two ways. It cannot be a
        // DECODE fallback: decoding is total, so a malformed child fails the whole document long
        // before this arm is reached, and swallowing that here would make this surface accept a
        // tree the conformant hosts refuse. And it cannot be a RENDER fallback invented locally —
        // what an error boundary catches is a normative decision, the wire specification does not
        // make it, and a native surface that guessed would disagree with the reference host about a
        // tree they both accept. Reaching this arm needs a specification change first; until then
        // the child is the whole of the behaviour, on every host, deliberately.
        is ErrorBoundary -> FuaranNode(k.child, ctx)
        is FragmentDecl -> FuaranNode(k.body, ctx)
        is FragmentRef -> InfoCard("Fragment", k.name)
    }
}

/**
 * The defined visible development placeholder for a kind a host deliberately leaves unimplemented
 * (never a silent skip). Structurally unreachable from [FuaranNode]'s exhaustive spine — a new kind
 * is a compile error — it exists so hosts have a loud, coverage-tracked fallback rather than a blank.
 */
@Composable
fun FallbackPlaceholder(discriminator: String) {
    LocalRenderCoverage.current?.fallback(discriminator)
    CBox(
        Modifier
            .border(1.dp, Color.Red, RoundedCornerShape(4.dp))
            .padding(6.dp)
            .testTag("fuaran-fallback"),
    ) {
        Text("⚠ unrendered node kind: $discriminator", color = Color.Red, fontSize = 12.sp)
    }
}

// --------------------------------------------------------------------------- //
// Shared helpers
// --------------------------------------------------------------------------- //

@Composable
private fun InfoCard(title: String, subtitle: String) {
    Card(Modifier.padding(2.dp)) {
        Column(Modifier.padding(8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 12.sp, color = Color.Gray)
        }
    }
}

@Composable
private fun RenderChildren(children: List<Node>, layout: BoxLayout, ctx: BindingContext) {
    when (layout) {
        is FlexLayout -> {
            val gap = (layout.gap ?: 4).dp
            if (layout.direction == Orientation.Horizontal) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) { children.forEach { FuaranNode(it, ctx) } }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(gap)) { children.forEach { FuaranNode(it, ctx) } }
            }
        }
        is GridLayout -> {
            val cols = layout.cols.coerceAtLeast(1)
            val gap = (layout.gap ?: 4).dp
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                children.chunked(cols).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) { rowItems.forEach { FuaranNode(it, ctx) } }
                }
            }
        }
        // WIRE_FORMAT 3.6.7 — `Grid` fills by ROW, `Masonry` by COLUMN, and that difference is the
        // whole content of the case. The HTML hosts realise it with the CSS multi-column family;
        // Compose has no multi-column primitive, so this projects the SEMANTIC rather than
        // approximating the mechanism: a Row of Columns whose children run DOWN each column in
        // document order, which is the reading order 3.6.7 pins. Note `chunked` cuts ROWS for the
        // grid arm above and COLUMNS here — the chunk size differs for that reason.
        is MasonryLayout -> {
            val cols = layout.cols.coerceAtLeast(1)
            val gap = (layout.gap ?: 4).dp
            val perColumn = if (children.isEmpty()) 1 else (children.size + cols - 1) / cols
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                children.chunked(perColumn).forEach { columnItems ->
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        columnItems.forEach { FuaranNode(it, ctx) }
                    }
                }
            }
        }
        AutoLayout -> Column { children.forEach { FuaranNode(it, ctx) } }
    }
}

// --------------------------------------------------------------------------- //
// Layout
// --------------------------------------------------------------------------- //

@Composable
private fun RenderBox(k: Box, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val parentSurface = LocalFuaranSurface.current
    val resolved = resolveNodeStateStyle("Box", boxRole = k.role, style = style)
    val body: @Composable () -> Unit = {
        k.heading?.let { Text(ctx.resolveText(it), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 2.dp)) }
        RenderChildren(k.children, k.layout, ctx)
    }
    if (resolvedTheme == null && (style?.surface == SurfaceRole.Region || style?.appearance == Appearance.Outline)) {
        CompositionLocalProvider(LocalFuaranSurface provides resolved.concreteSurface) {
            Card(Modifier.padding(4.dp)) { Column(Modifier.padding(10.dp)) { body() } }
        }
        return
    }
    val cornerRadius = (resolvedTheme?.spatial?.cornerRadiusPx?.toFloat() ?: 8f).dp
    val borderWidth = (resolvedTheme?.spatial?.borderWeightPx?.toFloat() ?: 1f).dp
    val shape = RoundedCornerShape(cornerRadius)
    val fillCol =
        when (val f = resolved.fill) {
            is ResolvedPaint.Solid -> f.color.toComposeColor()
            ResolvedPaint.Transparent ->
                if (resolvedTheme != null && resolved.concreteSurface != parentSurface) {
                    resolved.surfaceBg.toComposeColor()
                } else {
                    Color.Transparent
                }
        }
    val borderCol = (resolved.border as? ResolvedPaint.Solid)?.color?.toComposeColor()
    val pad =
        when (k.role) {
            BoxRole.Main -> 12.dp
            BoxRole.Section -> 10.dp
            BoxRole.Navigation, BoxRole.Header, BoxRole.Footer, BoxRole.Aside -> 8.dp
            BoxRole.Group ->
                if (resolved.concreteAppearance != ConcreteAppearance.Plain || resolved.concreteSurface != parentSurface) {
                    8.dp
                } else {
                    2.dp
                }
        }
    val outerPad =
        if (resolved.concreteSurface != parentSurface || borderCol != null || fillCol != Color.Transparent) {
            Modifier.padding(4.dp)
        } else {
            Modifier
        }
    var boxMod = outerPad.background(fillCol, shape)
    if (borderCol != null) {
        boxMod = boxMod.border(borderWidth, borderCol, shape)
    }
    boxMod = boxMod.padding(pad)

    val contentInk =
        if (resolvedTheme != null) {
            resolved.ink.toComposeColor()
        } else {
            LocalContentColor.current
        }
    CompositionLocalProvider(
        LocalFuaranSurface provides resolved.concreteSurface,
        LocalContentColor provides contentInk,
    ) {
        Column(modifier = boxMod) { body() }
    }
}

@Composable
private fun RenderDivider(k: Divider, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val mode = LocalFuaranThemeMode.current
    val resolved = resolveNodeStateStyle("Divider", style = style)
    val thickness = (resolvedTheme?.spatial?.borderWeightPx?.toFloat() ?: 1f).dp
    val label = k.label?.let { ctx.resolveText(it) }?.ifBlank { null }
    if (resolvedTheme == null) {
        if (label == null) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                HorizontalDivider(Modifier.weight(1f))
                Text(label, fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 8.dp))
                HorizontalDivider(Modifier.weight(1f))
            }
        }
        return
    }
    val ruleColor = resolved.decorativeRule.toComposeColor()
    val labelColor = resolvedTheme.surfacePalette(mode, resolved.concreteSurface).baselines.mutedInk.toComposeColor()
    if (label == null) {
        HorizontalDivider(Modifier.padding(vertical = 4.dp), thickness = thickness, color = ruleColor)
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        ) {
            HorizontalDivider(Modifier.weight(1f), thickness = thickness, color = ruleColor)
            Text(label, fontSize = 11.sp, color = labelColor, modifier = Modifier.padding(horizontal = 8.dp))
            HorizontalDivider(Modifier.weight(1f), thickness = thickness, color = ruleColor)
        }
    }
}

@Composable
private fun RenderSplitPanel(k: SplitPanel, ctx: BindingContext) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        k.children.forEach { CBox(Modifier.padding(2.dp)) { FuaranNode(it, ctx) } }
    }
}

@Composable
private fun RenderTabs(k: fuaran.ui.Tabs, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val parentSurface = LocalFuaranSurface.current
    val surface =
        resolvedTheme?.resolveConcreteSurface(
            parentSurface = parentSurface,
            nodeKind = "Tabs",
            boxRole = null,
            requestedSurface = style?.surface ?: SurfaceRole.Auto,
        ) ?: ConcreteSurface.fromWire(style?.surface ?: SurfaceRole.Auto) ?: parentSurface
    val active = ctx.resolveInt(k.activeIndex, 0).coerceIn(0, (k.children.size - 1).coerceAtLeast(0))
    CompositionLocalProvider(LocalFuaranSurface provides surface) {
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                k.children.indices.forEach { i ->
                    val label = k.tabHeaders?.getOrNull(i)?.let { ctx.resolveText(it.label) } ?: "Tab ${i + 1}"
                    val selected = i == active
                    val tabStyle =
                        resolveNodeStateStyle(
                            nodeKind = "Tabs",
                            style = style,
                            runtime = RuntimeState(
                                selection = if (selected) SelectionState.Selected else SelectionState.Unselected,
                            ),
                        )
                    val bg = (tabStyle.fill as? ResolvedPaint.Solid)?.color?.toComposeColor() ?: Color.Transparent
                    val ink = if (resolvedTheme != null) tabStyle.ink.toComposeColor() else Color.Unspecified
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            label,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = ink,
                            modifier = Modifier.background(bg, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                        tabStyle.selectionIndicator?.let { ind ->
                            CBox(Modifier.width(24.dp).height(2.dp).background(ind.toComposeColor())) {}
                        }
                    }
                }
            }
            HorizontalDivider()
            k.children.getOrNull(active)?.let { FuaranNode(it, ctx) }
        }
    }
}

@Composable
private fun RenderStepper(k: Stepper, ctx: BindingContext) {
    val active = ctx.resolveInt(k.activeStep, 0)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        k.children.forEachIndexed { i, child ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}. ", fontWeight = if (i == active) FontWeight.Bold else FontWeight.Normal)
                FuaranNode(child, ctx)
            }
        }
    }
}

@Composable
private fun RenderSummaryList(k: SummaryList, ctx: BindingContext) {
    Column {
        k.heading?.let { Text(ctx.resolveText(it), fontWeight = FontWeight.SemiBold) }
        k.children.forEach { FuaranNode(it, ctx) }
    }
}

@Composable
private fun RenderDisclosure(k: Disclosure, ctx: BindingContext) {
    val open = if (k.open is fuaran.ui.StaticBinding) ctx.resolveBool(k.open) else k.defaultOpen
    Column {
        Text((if (open) "▼ " else "▶ ") + ctx.resolveText(k.heading), fontWeight = FontWeight.SemiBold)
        if (open) Column(Modifier.padding(start = 12.dp)) { k.children.forEach { FuaranNode(it, ctx) } }
    }
}

@Composable
private fun RenderModal(k: Modal, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val resolved = resolveNodeStateStyle("Modal", style = style)
    if (resolvedTheme == null) {
        CompositionLocalProvider(LocalFuaranSurface provides resolved.concreteSurface) {
            Card(Modifier.padding(4.dp)) {
                Column(Modifier.padding(10.dp)) {
                    k.heading?.let { Text(ctx.resolveText(it), fontWeight = FontWeight.Bold) }
                    k.children.forEach { FuaranNode(it, ctx) }
                }
            }
        }
        return
    }
    val shape = RoundedCornerShape((resolvedTheme.spatial?.cornerRadiusPx?.toFloat() ?: 8f).dp)
    val borderWidth = (resolvedTheme.spatial?.borderWeightPx?.toFloat() ?: 1f).dp
    val bg = (resolved.fill as? ResolvedPaint.Solid)?.color?.toComposeColor() ?: resolved.surfaceBg.toComposeColor()
    val borderCol = (resolved.border as? ResolvedPaint.Solid)?.color?.toComposeColor() ?: resolved.decorativeRule.toComposeColor()
    CompositionLocalProvider(
        LocalFuaranSurface provides resolved.concreteSurface,
        LocalContentColor provides resolved.ink.toComposeColor(),
    ) {
        Column(
            Modifier
                .padding(4.dp)
                .background(bg, shape)
                .border(borderWidth, borderCol, shape)
                .padding(10.dp),
        ) {
            k.heading?.let { Text(ctx.resolveText(it), fontWeight = FontWeight.Bold, color = resolved.ink.toComposeColor()) }
            k.children.forEach { FuaranNode(it, ctx) }
        }
    }
}

@Composable
private fun RenderScrollArea(k: ScrollArea, ctx: BindingContext) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        k.children.forEach { FuaranNode(it, ctx) }
    }
}

@Composable
private fun RenderSwitch(k: Switch, ctx: BindingContext) {
    // `on` is the more specific declaration and wins where both are present; the decoder has
    // already refused a Switch carrying neither, so the elvis tail is unreachable rather than a
    // silent default-to-empty.
    val selector = k.on ?: k.stateKey?.let { fuaran.ui.StateBinding(it) }
    val current = selector?.let { ctx.resolve(it) }
    // Phase 1535 — first-match-wins over BOTH case spellings, in AUTHORED order:
    // `firstOrNull` evaluates case *n* fully before considering case *n+1*, so the matches are
    // not batched ahead of the predicates. The two spellings consult different things. A
    // MatchCondition compares a literal against the selector and is taken only when the selector
    // RESOLVED — an absent selector is not the empty string, so a switch with no `on` and no
    // state key must not fall into a `match("")` case. A WhenCondition consults no selector at
    // all, which is why an all-predicate switch needs none, and is taken on a RESOLVED `true`
    // only: a resolved `false`, an unresolved binding and an errored one all fall through to the
    // next case and ultimately to `default`, which is what `resolveBool` already answers.
    val chosen =
        k.cases.firstOrNull { case ->
            when (val cond = case.condition) {
                is MatchCondition -> current != null && cond.value == current
                is WhenCondition -> ctx.resolveBool(cond.binding)
            }
        }?.child ?: k.default
    FuaranNode(chosen, ctx)
}

// --------------------------------------------------------------------------- //
// Display
// --------------------------------------------------------------------------- //

@Composable
private fun RenderHeading(k: Heading, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val rs = resolveStyle(style)
    val resolved = resolveNodeStateStyle("Heading", style = style)
    val size = (headingSizeSp(style?.role, k.level) * rs.scale).sp
    val ink = if (resolvedTheme != null) resolved.ink.toComposeColor() else Color.Unspecified
    Text(ctx.resolveText(k.text), fontSize = size, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.padding(vertical = 2.dp))
}

@Composable
private fun RenderTextNode(k: TextNode, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val rs = resolveStyle(style)
    val resolved = resolveNodeStateStyle("Text", style = style)
    val tint =
        if (resolvedTheme != null) {
            resolved.ink.toComposeColor()
        } else if (style != null && style.tone != ToneVariant.Default) {
            rs.swatch.accent
        } else {
            Color.Unspecified
        }
    Text(
        ctx.resolveText(k.text),
        fontWeight = rs.weight,
        color = tint,
        modifier = Modifier.padding(2.dp),
    )
}

@Composable
private fun RenderMarkdownText(k: Markdown, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val resolved = resolveNodeStateStyle("Markdown", style = style)
    val tint = if (resolvedTheme != null) resolved.ink.toComposeColor() else Color.Unspecified
    Text(ctx.resolveText(k.text), color = tint, modifier = Modifier.padding(2.dp))
}

@Composable
private fun RenderMetric(k: Metric, style: SemanticStyle?, ctx: BindingContext) {
    // The metric value carries the tone accent — server-emitted tone, native styling.
    val accent = tone(style?.tone ?: ToneVariant.Default).accent
    Column(Modifier.padding(4.dp)) {
        Text(ctx.resolveText(k.label), fontSize = 12.sp, color = Color.Gray)
        Text(ctx.resolve(k.value), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = accent)
        k.subtext?.let { Text(ctx.resolveText(it), fontSize = 11.sp, color = Color.Gray) }
        k.trend?.let {
            val text = ctx.resolve(it)
            val sentiment = trendSentiment(k.trendPolarity, text)
            val tint = when (sentiment) {
                TrendSentiment.Improving -> tone(ToneVariant.Success).accent
                TrendSentiment.Regressing -> tone(ToneVariant.Critical).accent
                TrendSentiment.Unchanged, null -> tone(ToneVariant.Subdued).accent
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sentiment != null) {
                    Text(
                        sentiment.glyph,
                        fontSize = 11.sp,
                        color = tint,
                        modifier = Modifier
                            .padding(end = 3.dp)
                            .semantics {
                                contentDescription = sentiment.label
                                role = Role.Image
                            },
                    )
                }
                Text(text, fontSize = 11.sp, color = tint)
            }
        }
    }
}

@Composable
private fun RenderBadge(k: Badge, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    if (resolvedTheme != null) {
        val resolved = resolveNodeStateStyle("Badge", style = style)
        val shape = RoundedCornerShape(8.dp)
        val bg = (resolved.fill as? ResolvedPaint.Solid)?.color?.toComposeColor() ?: Color.Transparent
        val borderCol = (resolved.border as? ResolvedPaint.Solid)?.color?.toComposeColor()
        var mod = Modifier.background(bg, shape)
        if (borderCol != null) mod = mod.border(1.dp, borderCol, shape)
        CBox(mod.padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text(ctx.resolveText(k.label), fontSize = 12.sp, color = resolved.ink.toComposeColor())
        }
        return
    }
    val swatch = tone(style?.tone ?: ToneVariant.Subdued)
    CBox(
        Modifier
            .background(swatch.container, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(ctx.resolveText(k.label), fontSize = 12.sp, color = swatch.onContainer)
    }
}

@Composable
private fun RenderSparkline() {
    CBox(
        Modifier
            .width(80.dp)
            .height(16.dp)
            .background(Color(0xFFB0BEC5), RoundedCornerShape(2.dp)),
    ) {}
}

@Composable
private fun RenderCallout(k: Callout, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    if (resolvedTheme != null) {
        val resolved = resolveNodeStateStyle("Callout", style = style)
        val shape = RoundedCornerShape((resolvedTheme.spatial?.cornerRadiusPx?.toFloat() ?: 6f).dp)
        val bg = (resolved.fill as? ResolvedPaint.Solid)?.color?.toComposeColor() ?: Color.Transparent
        val borderCol = (resolved.border as? ResolvedPaint.Solid)?.color?.toComposeColor()
        var mod = Modifier.background(bg, shape)
        if (borderCol != null) mod = mod.border(1.dp, borderCol, shape)
        CBox(mod.padding(4.dp)) {
            Column(Modifier.padding(10.dp)) {
                k.heading?.let { Text(ctx.resolveText(it), fontWeight = FontWeight.Bold, color = resolved.ink.toComposeColor()) }
                Text(ctx.resolveText(k.body), color = resolved.ink.toComposeColor())
            }
        }
        return
    }
    val swatch = tone(style?.tone ?: ToneVariant.Default)
    CBox(Modifier.background(swatch.container, RoundedCornerShape(6.dp)).padding(4.dp)) {
        Column(Modifier.padding(10.dp)) {
            k.heading?.let { Text(ctx.resolveText(it), fontWeight = FontWeight.Bold, color = swatch.onContainer) }
            Text(ctx.resolveText(k.body), color = swatch.onContainer)
        }
    }
}

@Composable
private fun RenderProgress(k: Progress, style: SemanticStyle?, ctx: BindingContext) {
    Column {
        k.label?.let { Text(ctx.resolveText(it), fontSize = 12.sp) }
        val accent = tone(style?.tone ?: ToneVariant.Default).accent
        if (k.indeterminate) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
        } else {
            LinearProgressIndicator(
                progress = { ctx.resolveDouble(k.fraction, 0.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = accent,
            )
        }
        k.caveat?.let { Text(ctx.resolveText(it), fontSize = 11.sp, color = Color.Gray) }
    }
}

@Composable
private fun RenderSkeleton(k: Skeleton) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(k.rows.coerceIn(0, 20)) {
            CBox(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .background(Color(0xFFEEEEEE), RoundedCornerShape(2.dp)),
            ) {}
        }
    }
}

@Composable
private fun RenderLabelValueRow(k: LabelValueRow, style: SemanticStyle?, ctx: BindingContext) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(ctx.resolveText(k.label), color = Color.Gray)
        Text(
            ctx.resolve(k.value),
            fontWeight = if (style?.emphasis == Emphasis.Loud) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun RenderFact(k: Fact, style: SemanticStyle?, ctx: BindingContext) {
    // The labeled text-fact — Metric's complementary kind: label + TextSource value.
    val accent = tone(style?.tone ?: ToneVariant.Default).accent
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(ctx.resolveText(k.label), color = Color.Gray)
        Column(horizontalAlignment = Alignment.End) {
            Text(
                ctx.resolveText(k.value),
                fontWeight = if (style?.emphasis == Emphasis.Loud) FontWeight.Bold else FontWeight.Normal,
                color = accent,
            )
            k.help?.let { Text(ctx.resolveText(it), fontSize = 11.sp, color = Color.Gray) }
        }
    }
}

@Composable
private fun RenderIcon(k: Icon, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val resolved = resolveNodeStateStyle("Icon", style = style)
    val px = when (k.size) {
        IconSize.Small -> 12.sp
        IconSize.Medium -> 16.sp
        IconSize.Large -> 22.sp
    }
    val tint = if (resolvedTheme != null) resolved.iconInk.toComposeColor() else tone(style?.tone ?: ToneVariant.Default).accent
    Text(
        text = k.icon,
        fontSize = px,
        color = tint,
        modifier = Modifier
            .padding(2.dp)
            .semantics {
                val described = k.label
                if (described != null) {
                    contentDescription = described
                    role = Role.Image
                } else {
                    hideFromAccessibility()
                }
            },
    )
}

@Composable
private fun RenderLink(k: Link, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val linkTone = if (style == null || style.tone == ToneVariant.Default) ToneVariant.Brand else style.tone
    val linkStyle = (style ?: SemanticStyle()).copy(tone = linkTone)
    val tint =
        if (resolvedTheme != null) {
            resolveNodeStateStyle("Link", style = linkStyle).ink.toComposeColor()
        } else {
            Color(0xFF1565C0)
        }
    Text(ctx.resolveText(k.label), color = tint, textDecoration = TextDecoration.Underline, modifier = Modifier.padding(2.dp))
}

@Composable
private fun RenderImage(k: Image, ctx: BindingContext) {
    // Render floor has no network image loader — a labelled placeholder box (visible, non-fallback).
    CBox(
        Modifier
            .size(72.dp)
            .background(Color(0xFFF0F0F0), RoundedCornerShape(4.dp))
            .border(1.dp, Color(0xFFCCCCCC), RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(ctx.resolveText(k.alt).ifEmpty { "image" }, fontSize = 10.sp, color = Color.Gray)
    }
}

/**
 * The media surface (WIRE_FORMAT.md 3.6.6).
 *
 * **This floor has no player**, exactly as it has no network image loader — pulling a playback
 * engine in would break the dependency-light property this module holds, and a decoding surface is
 * not where that decision belongs. So the arm is a visible, labelled transport tile: a real arm of
 * the floor (never [FallbackPlaceholder]), stating what the document declares.
 *
 * Of the section's three normative render obligations, one binds a surface that renders nothing and
 * two are discharged by construction — worth stating, because an arm that silently satisfies an
 * obligation by not reaching it is indistinguishable from one that ignores it:
 *
 *  * **The accessible name is emitted ALWAYS.** `label` is required on the wire precisely because a
 *    transport is never decorative, and it lands here as `contentDescription` on the tile. This is
 *    the obligation that binds, and it binds even with nothing playing: a control announced as
 *    "video" and nothing more tells the reader a player exists and nothing about what it plays.
 *  * **`autoplay` is never emitted without muting**, because nothing here starts playback at all.
 *    The tile SAYS the document declared autoplay rather than acting on it. A future arm that
 *    genuinely plays must emit the pair or neither — the constraint is what the declaration MEANS,
 *    not a default a caller overrides — and every mainstream client blocks unmuted autoplay anyway,
 *    so honouring one half produces a player that silently never starts.
 *  * **[Audio] has no autoplay pathway**, and that is enforced by the TYPE rather than by this
 *    function: the case declares no such slot, so there is nothing to branch on and no arm below
 *    can reach one. That is the whole reason the wire models the variant as a sum rather than as a
 *    flag beside a `mediaType` string.
 *
 * `src` and `poster` are NOT fetched here, so neither passes the §19 floor at this site. When a
 * real player arm lands it must route both through `FuaranUrlPolicy` in the same change — and drop
 * a refused `poster` rather than substituting one, per the accessor's own note.
 */
@Composable
private fun RenderMedia(k: Media, ctx: BindingContext) {
    val name = ctx.resolveText(k.label)
    // Bound to a local first: `Media.kind` is a `val` in another module, where the compiler cannot
    // prove it unchanged, so no smart cast is available off the property itself. Same reason
    // `RenderIcon` binds `k.label` before reading it.
    val variant = k.kind
    val surface = if (variant is Video) "video" else "audio"
    val declared =
        buildList {
            if (variant is Video && variant.autoplay) add("autoplay+muted")
            if (k.loop) add("loop")
            if (!k.controls) add("no transport")
            if (variant is Video && variant.poster != null) add("poster")
        }
    Column {
        CBox(
            Modifier
                .fillMaxWidth()
                .height(72.dp)
                .background(Color(0xFFF0F0F0), RoundedCornerShape(4.dp))
                .border(1.dp, Color(0xFFCCCCCC), RoundedCornerShape(4.dp))
                // The one obligation that binds a surface rendering no playback: the accessible
                // name, always, resolved from the required `label`.
                .semantics(mergeDescendants = true) { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("▶ $surface", fontSize = 12.sp, color = Color.Gray)
                Text(name, fontSize = 10.sp, color = Color.Gray)
                if (declared.isNotEmpty()) Text(declared.joinToString(" · "), fontSize = 9.sp, color = Color.Gray)
            }
        }
        RenderMediaTracks(k, ctx)
        RenderMediaTranscript(k, ctx)
    }
}

/**
 * The text-track menu (WIRE_FORMAT.md 3.6.6, Phase 1110).
 *
 * A `<track>` is markup a user agent turns into a menu, and this floor has neither. What it does
 * have is the two rules that decide what such a menu SAYS, and both are ordinary logic over the
 * decoded list rather than anything a player owns — so they are discharged here rather than
 * exempted, and the emitted rows are what the Compose gate asserts them against:
 *
 *  * **Authored order is preserved, never re-sorted.** The opposite of `srcSet`'s rule and not an
 *    inconsistency with it: a browser picks ONE candidate from a srcset by an algorithm, so
 *    ordering it is canonicalisation, while a reader picks a track from a menu built in DOCUMENT
 *    order, so ordering it is rewriting someone else's menu.
 *  * **At most one default per KIND, first election wins.** A document electing two default
 *    captions tracks is legal bytes — the decoder does not refuse it, because HTML leaves the case
 *    undefined — so the RENDERER resolves it, and every host resolves it the same way. The later
 *    election keeps its ROW and loses only its claim on the menu, which is why the losing track is
 *    still listed here. The election is per kind, so a captions default and a subtitles default
 *    coexist.
 *
 * The track's `src` is never fetched and its destination never emitted, which is why
 * `Media/refused-source-dropped` stays a declared exemption: a real player arm owes every track
 * source the §19 floor (`TrackEntry.sanitizedSrc`) and owes a refused one the DROP remedy.
 */
@Composable
private fun RenderMediaTracks(k: Media, ctx: BindingContext) {
    if (k.tracks.isEmpty()) return
    val defaultedKinds = mutableSetOf<TrackKind>()
    // `map` over the list AS IT ARRIVED — the ordering rule is that nothing sorts, so the
    // resolution walks the authored order and the first election of a kind is the one honoured.
    val rows =
        k.tracks.map { t ->
            val honoured = t.default && defaultedKinds.add(t.kind)
            val label = ctx.resolveText(t.label)
            "${t.kind} · ${t.srcLang} · $label" + if (honoured) " · default" else ""
        }
    Column(Modifier.padding(top = 2.dp)) {
        for (row in rows) Text(row, fontSize = 9.sp, color = Color.Gray)
    }
}

/**
 * The transcript disclosure (3.6.6, Phase 1110).
 *
 * The obligation is placement plus naming: the transcript renders BESIDE the transport and never
 * inside it, and it carries the MEDIA's resolved label as its own accessible name so a reader
 * meeting it out of context is told which recording it transcribes. Both halves are structural
 * rather than markup-specific, so both are discharged here: this composable is a sibling of the
 * tile in the enclosing [Column], never a child of it, and its semantics name is the media's
 * label rather than the transcript text.
 *
 * The `<details>` collapse itself is not reproduced — this floor renders the text — and that is a
 * presentation difference rather than an unmet claim: the obligation is about where the transcript
 * is and what it is called, not about whether it starts folded.
 */
@Composable
private fun RenderMediaTranscript(k: Media, ctx: BindingContext) {
    val transcript = k.transcript?.let { ctx.resolveText(it) } ?: return
    if (transcript.isBlank()) return
    val name = ctx.resolveText(k.label)
    Column(Modifier.padding(top = 2.dp).semantics(mergeDescendants = true) { contentDescription = name }) {
        Text("Transcript", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.Gray)
        Text(transcript, fontSize = 10.sp, color = Color.Gray)
    }
}

/**
 * The sandboxed third-party embed (WIRE_FORMAT.md 3.6.8 + 19.1, Phase 1111).
 *
 * **This floor mounts no browsing context**, exactly as it runs no player and loads no image over
 * the network — an embed's whole content is a third-party document EXECUTING, and standing one up
 * is not a decision a decoding surface makes on a consumer's behalf. So the arm is a visible,
 * labelled frame tile: a real arm of the exhaustive floor, never [FallbackPlaceholder], stating
 * what the document declares.
 *
 * One of the section's obligations binds a surface that mounts nothing, and it is the same one the
 * media tile honours: **the accessible name is emitted ALWAYS.** `title` is required on the wire
 * precisely because a frame is a focus container with no decorative case, and it lands here as
 * `contentDescription`.
 *
 * The other two are declared exemptions with reasons, and each is pinned by a supporting test so
 * the exemption reads as a decision rather than a gap: the tile STATES the granted relaxations in
 * the vocabulary's declaration order (and says plainly that an empty list grants nothing, which is
 * the polarity most easily lost), and it NEVER shows the source destination.
 *
 * **Forward-coupling.** An arm that genuinely mounts a frame must, in the same change, route `src`
 * through [fuaran.ui.sanitizedSrc]'s `embed` class — `https` and nothing else, no schemeless
 * reference — emit no source attribute at all on refusal rather than substituting one, emit the
 * sandbox declaration unconditionally and empty when nothing is granted, and retire both
 * exemptions for real checkers.
 */
@Composable
private fun RenderEmbed(k: Embed, ctx: BindingContext) {
    val title = ctx.resolveText(k.title)
    // Declaration order, de-duplicated: the ENUM's order, never the document's, so two documents
    // naming the same set state the same thing. (The wire preserves what the document authored;
    // the determinism is established at render time — 3.6.8 obligation 2.)
    val granted = EmbedPermission.entries.filter { it in k.permissions }
    val ratio = if (k.aspectRatio == ImageAspect.Natural) null else k.aspectRatio.name
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFFF0F0F0), RoundedCornerShape(4.dp))
            .border(1.dp, Color(0xFFCCCCCC), RoundedCornerShape(4.dp))
            .padding(8.dp)
            .semantics(mergeDescendants = true) { contentDescription = title },
    ) {
        Text("▢ embed", fontSize = 12.sp, color = Color.Gray)
        Text(title, fontSize = 10.sp, color = Color.Gray)
        // The empty list is TOTAL DENIAL and the tile says so rather than staying silent: an
        // absent line and a line reading "no permissions granted" are the same bytes and very
        // different statements to a reader auditing what a page grants a third party.
        Text(
            if (granted.isEmpty()) "no permissions granted" else granted.joinToString(" · ") { it.name },
            fontSize = 9.sp,
            color = Color.Gray,
        )
        if (ratio != null) Text(ratio, fontSize = 9.sp, color = Color.Gray)
    }
}

/**
 * Recursive disclosure with tree semantics (WIRE_FORMAT.md 3.6.12, Phase 1120).
 *
 * The one claim `render-fidelity.json` declares for this kind is **the stated accessible name**,
 * and it is honoured here: each row announces its OWN visible label. A `treeitem` owns its child
 * group, so a name computed from contents reads the whole branch out as the row's own name — which
 * is exactly what `mergeDescendants` on a row containing its children would produce, and is why
 * the label element is a leaf and the child group its SIBLING rather than its content.
 *
 * **What this floor does not carry, stated rather than implied.** Compose has no `tree` /
 * `treeitem` role and no `aria-level` / `aria-setsize` / `aria-posinset`, so the hierarchy is
 * conveyed by INDENTATION alone; there is no roving tabindex, no key bindings and no selection
 * affordance. And the tree renders FULLY EXPANDED whatever `expandedStateKey` names, because this
 * floor holds no state store to read the open-row set from — for a tree naming no key that is the
 * specified rendering, and for one that does name a key it is a degradation, recorded in
 * `docs/RENDER-PROJECTION.md` rather than papered over with a toggle that writes nothing. None of
 * those is a declared obligation, so none is silently claimed here.
 */
@Composable
private fun RenderTree(k: Tree, ctx: BindingContext) {
    Column {
        for (item in k.items) RenderTreeRow(item, 1, ctx)
    }
}

@Composable
private fun RenderTreeRow(item: TreeItem, level: Int, ctx: BindingContext) {
    val name = ctx.resolveText(item.label)
    Column {
        Row(Modifier.padding(start = ((level - 1) * 12).dp), verticalAlignment = Alignment.CenterVertically) {
            // Expandability is derived from the presence of children and from nothing else
            // (3.6.12 obligation 8). A leaf carries no marker: a marker on a leaf asserts a
            // collapsed subtree that does not exist.
            if (item.children.isNotEmpty()) Text("▾ ", fontSize = 11.sp, color = Color.Gray)
            item.icon?.let { Text("$it ", fontSize = 9.sp, color = Color.Gray) }
            // STATED, not computed — and on a leaf element, so the branch below is not swallowed
            // into this row's own name.
            Text(name, fontSize = 13.sp, modifier = Modifier.semantics { contentDescription = name })
        }
        for (child in item.children) RenderTreeRow(child, level + 1, ctx)
    }
}

@Composable
private fun RenderList(k: ListNode, ctx: BindingContext) {
    Column {
        k.items.forEachIndexed { i, item ->
            val marker = if (k.ordered) "${i + 1}. " else "• "
            Text(marker + ctx.resolveText(item))
        }
    }
}

@Composable
private fun RenderToast(k: Toast, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    if (resolvedTheme != null) {
        val resolved = resolveNodeStateStyle("Toast", style = style)
        val shape = RoundedCornerShape((resolvedTheme.spatial?.cornerRadiusPx?.toFloat() ?: 6f).dp)
        val bg = (resolved.fill as? ResolvedPaint.Solid)?.color?.toComposeColor() ?: Color.Transparent
        val borderCol = (resolved.border as? ResolvedPaint.Solid)?.color?.toComposeColor()
        var mod = Modifier.background(bg, shape)
        if (borderCol != null) mod = mod.border(1.dp, borderCol, shape)
        CBox(mod.padding(4.dp)) {
            Text(ctx.resolveText(k.message), color = resolved.ink.toComposeColor(), modifier = Modifier.padding(8.dp))
        }
        return
    }
    val swatch = tone(style?.tone ?: ToneVariant.Default)
    CBox(Modifier.background(swatch.container, RoundedCornerShape(6.dp)).padding(4.dp)) {
        Text(ctx.resolveText(k.message), color = swatch.onContainer, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun RenderCodeBlock(k: CodeBlock) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val mode = LocalFuaranThemeMode.current
    val syntax = resolvedTheme?.codeSyntax(mode)
    val bg = syntax?.bg?.toComposeColor() ?: Color(0xFFF5F5F5)
    val fg = syntax?.fg?.toComposeColor() ?: Color.Unspecified
    CBox(Modifier.background(bg, RoundedCornerShape(4.dp)).padding(8.dp)) {
        Text(k.code, color = fg, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
    }
}

@Composable
private fun RenderDrawing(k: Drawing, ctx: BindingContext) {
    Card(Modifier.padding(2.dp)) {
        Column(Modifier.padding(8.dp)) {
            k.title?.let { Text(ctx.resolveText(it), fontWeight = FontWeight.SemiBold) }
            Text("Drawing · ${k.shapes.size} shape(s)", fontSize = 12.sp, color = Color.Gray)
            k.shapes.filterIsInstance<LabelShape>().forEach { Text(ctx.resolveText(it.text), fontSize = 12.sp) }
        }
    }
}

// --------------------------------------------------------------------------- //
// Input (render-only — interaction is Phase 545)
// --------------------------------------------------------------------------- //

@Composable
private fun RenderForm(k: Form, ctx: BindingContext) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(4.dp)) {
        k.fields.forEach { RenderFormField(it, ctx) }
        M3Button(onClick = {}, enabled = !ctx.resolveBool(k.disabled)) { Text(ctx.resolveText(k.submitLabel)) }
    }
}

@Composable
private fun RenderFormField(field: FormField, ctx: BindingContext) {
    val label = ctx.resolveText(field.label) + if (field.required) " *" else ""
    // Write-back (Phase 545): a state-backed field edit writes through the session's $state channel
    // when a live host is present; the session (Rust validator) is the authority on acceptance.
    //
    // **Every text-bearing arm below keeps its own `remember { mutableStateOf(...) }` buffer, and the
    // sink call is fire-and-forget (Phase 1541).** Both halves are needed for typing not to stall.
    // The local buffer means a keystroke is shown from the buffer rather than from a tree that has
    // been round-tripped; and since 1541 `FuaranHost.writeBack` returns immediately, so the session
    // call and the re-decode no longer run inside `onValueChange` on the main thread. An arm that
    // rendered `ctx.resolve(kind.value)` directly instead of a remembered buffer would put a
    // round trip between the key press and the character — do not "simplify" one into that shape.
    val sink = LocalActionSink.current
    when (val kind = field.kind) {
        is TextField -> {
            var v by remember { mutableStateOf(ctx.resolve(kind.value)) }
            val key = stateKeyOf(kind.value)
            OutlinedTextField(
                value = v,
                onValueChange = { v = it; if (key != null) sink?.writeBack(key, it) },
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is NumberField -> {
            var v by remember { mutableStateOf(ctx.resolve(kind.value)) }
            val key = stateKeyOf(kind.value)
            OutlinedTextField(
                value = v,
                onValueChange = { v = it; if (key != null) sink?.writeBack(key, it) },
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is TextAreaField -> {
            var v by remember { mutableStateOf(ctx.resolve(kind.value)) }
            val key = stateKeyOf(kind.value)
            OutlinedTextField(
                value = v,
                onValueChange = { v = it; if (key != null) sink?.writeBack(key, it) },
                label = { Text(label) },
                minLines = kind.rows.coerceIn(1, 12),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is CheckboxField -> {
            var checked by remember { mutableStateOf(ctx.resolveBool(kind.value)) }
            val key = stateKeyOf(kind.value)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { checked = it; if (key != null) sink?.writeBack(key, it) })
                Text(label)
            }
        }
        is ToggleField -> {
            // The switch affordance over the same boolean slot as CheckboxField. Write-back is
            // wired for the same reason it is there: the control is genuinely interactive, so
            // omitting the sink would leave a switch that moves and changes nothing.
            var on by remember { mutableStateOf(ctx.resolveBool(kind.value)) }
            val key = stateKeyOf(kind.value)
            Row(verticalAlignment = Alignment.CenterVertically) {
                M3Switch(checked = on, onCheckedChange = { on = it; if (key != null) sink?.writeBack(key, it) })
                Text(label)
            }
        }
        is ChoiceField -> {
            // NON-WRITABLE BY CONSTRUCTION (Phase 667 audit). This arm is `readOnly`, so
            // `onValueChange` never fires from user input — there is no dropdown to pick from.
            // Wiring `writeBack` here would be DEAD CODE that merely looked like a fix; the real
            // remedy is a genuine choice control (an ExposedDropdownMenuBox), which is renderer
            // feature work rather than closing a write-back gap. Recorded here so the next reader
            // sees a decision, not an omission.
            val v = ctx.resolve(kind.value)
            OutlinedTextField(value = v, onValueChange = {}, label = { Text(label) }, readOnly = true, modifier = Modifier.fillMaxWidth())
        }
        // 3.6.9 (Phase 1113) — the searchable form of Choice. WRITABLE, unlike the `ChoiceField`
        // arm above, and the difference is the control rather than an inconsistency: a combobox IS
        // a text input a reader types into, so `onValueChange` genuinely fires from user input and
        // an arm that swallowed it would be a control that types and commits nothing.
        //
        // It is writable in BOTH polarities of `allowFreeText`, which is the specified floor: the
        // static-host floor is `<input type="text" list="…">`, and a datalist is a SUGGESTION list
        // — HTML has no native membership constraint for one. Per §3.6.9 obligation 4, membership
        // is not enforceable by any static host and MUST NOT be claimed as if it were; per §22 a
        // host that accepts submissions re-checks membership server-side.
        //
        // NO `role="combobox"` / `aria-expanded` is emitted (obligation 3's MUST NOT): this floor
        // has no popup, and a claim that can never become true replaces the platform's correct
        // semantics with inert markup. The resolved option source is SHOWN instead, which is the
        // one thing that distinguishes a combobox from a plain text field on a floor with no popup.
        is ComboboxField -> {
            var v by remember { mutableStateOf(ctx.resolve(kind.value)) }
            val key = stateKeyOf(kind.value)
            val options = ctx.resolve(kind.options)
            Column {
                OutlinedTextField(
                    value = v,
                    onValueChange = { v = it; if (key != null) sink?.writeBack(key, it) },
                    label = { Text(label) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (options.isNotEmpty()) Text(options, fontSize = 9.sp, color = Color.Gray)
            }
        }
        is SegmentedChoiceField -> {
            val selected = ctx.resolve(kind.value)
            val key = stateKeyOf(kind.value)
            val options = ctx.resolve(kind.options).split(",").map { it.trim() }.filter { it.isNotEmpty() }
            Column {
                Text(label, fontSize = 12.sp, color = Color.Gray)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.ifEmpty { listOf(selected.ifEmpty { "—" }) }.forEach { opt ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = opt == selected,
                                onClick = { if (key != null) sink?.writeBack(key, opt) },
                            )
                            Text(opt)
                        }
                    }
                }
            }
        }
        is RangedNumberField -> {
            // `resolveDouble`, narrowed at the Compose boundary — see the note on the progress arm.
            var v by remember { mutableStateOf(ctx.resolveDouble(kind.value, kind.min ?: 0.0).toFloat()) }
            val key = stateKeyOf(kind.value)
            Column {
                Text("$label: $v", fontSize = 12.sp)
                Slider(
                    value = v,
                    onValueChange = { v = it; if (key != null) sink?.writeBack(key, it.toDouble()) },
                    valueRange = (kind.min ?: 0.0).toFloat()..(kind.max ?: 100.0).toFloat(),
                )
            }
        }
        is RangeField -> {
            // The dual-thumb pair (0.2.0). Floor: render the bound {min,max} pair as a read-only
            // summary + a slider over the span midpoint (a full dual-thumb control is a later pass).
            // NON-WRITABLE BY CONSTRUCTION (Phase 667 audit): the slider shows a midpoint, not the
            // pair, so committing its value would write a number into a {min,max} slot — worse than
            // writing nothing. The write-back lands with the real dual-thumb control.
            val pair = ctx.resolve(kind.value)
            Column {
                Text("$label: ${pair.ifEmpty { "—" }}", fontSize = 12.sp)
                Slider(
                    value = ((kind.min ?: 0.0).toFloat() + (kind.max ?: 100.0).toFloat()) / 2f,
                    onValueChange = {},
                    valueRange = (kind.min ?: 0.0).toFloat()..(kind.max ?: 100.0).toFloat(),
                )
            }
        }
        is DateTimeField -> {
            var v by remember { mutableStateOf(ctx.resolve(kind.value)) }
            val key = stateKeyOf(kind.value)
            OutlinedTextField(
                value = v,
                onValueChange = { v = it; if (key != null) sink?.writeBack(key, it) },
                label = { Text("$label (${kind.variant})") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // 0.7.0 — the single-control date range. The structural intent that carries
        // over from the reference renderer is ONE pair with ONE write-back, not two
        // coordinated DateFields — so this is a single field over the resolved
        // "from – to" pair rather than two independent controls.
        is DateTimeRangeField -> {
            var v by remember { mutableStateOf(ctx.resolve(kind.value)) }
            val key = stateKeyOf(kind.value)
            OutlinedTextField(
                value = v,
                onValueChange = { v = it; if (key != null) sink?.writeBack(key, it) },
                label = { Text("$label (${kind.variant} range)") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // 3.6.19 (Phase 1121) — SEVERAL values accumulated as chips. The list is ORDERED and a
        // host must not sort or de-duplicate it, so the chips render in the order the resolved
        // value carries them.
        //
        // NON-WRITABLE BY CONSTRUCTION (the Phase 667 audit's second group): there is no entry
        // field and no per-chip removal affordance, so `onValueChange` can never fire from user
        // input and a write-back here would be dead code that merely looked like a fix. The real
        // remedy is a genuine chip control, which is renderer feature work.
        //
        // `allowFreeText` is SHOWN rather than enforced, on 3.6.9 obligation 4's reasoning — no
        // static surface can enforce membership and a host MUST NOT claim it can. Note the
        // polarity: it omits at `true` here, the OPPOSITE of ComboboxField, so the hint appears on
        // this case's RESTING shape.
        is TokensField -> {
            val chips = ctx.resolve(kind.value).split(",").map { it.trim() }.filter { it.isNotEmpty() }
            Column {
                Text(label + if (kind.allowFreeText) " (free text)" else "", fontSize = 12.sp, color = Color.Gray)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    chips.ifEmpty { listOf("—") }.forEach { chip ->
                        Text(
                            chip,
                            fontSize = 12.sp,
                            modifier =
                                Modifier
                                    .background(Color(0xFFEEEEEE), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        // 3.6.17 (Phase 1130) — a subjective score on a small ordinal scale. The value is a float
        // even where nothing can type a fraction, because the commonest rating a reader sees is an
        // AVERAGE arriving through a query — so the pips are filled against the resolved value and
        // the number is printed beside them rather than rounded away.
        //
        // NON-WRITABLE BY CONSTRUCTION: the pips are drawn, not pressed. `allowHalf` is
        // deliberately NOT read — it governs ENTRY, never display, and this floor has no entry, so
        // showing it would be a claim about a control that is not here.
        is RatingField -> {
            // The printed score is the RESOLVED LEXEME, not a re-serialised Double: the wire
            // carries a number as its source text, so a value round-tripped through Double comes
            // back as a string the author never wrote. `resolveDouble` is used only to decide
            // which pips are filled, where a lost digit costs a pixel.
            val shown = ctx.resolve(kind.value)
            val score = ctx.resolveDouble(kind.value, 0.0)
            val positions = kind.max.coerceAtLeast(1)
            Column {
                Text(label, fontSize = 12.sp, color = Color.Gray)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    (1..positions).forEach { i ->
                        CBox(
                            Modifier
                                .size(8.dp)
                                .background(
                                    if (i <= score) Color(0xFF6E6E6E) else Color(0xFFDDDDDD),
                                    RoundedCornerShape(4.dp),
                                ),
                        )
                    }
                    Text("${shown.ifEmpty { "—" }} / $positions", fontSize = 12.sp, color = Color.Gray)
                }
            }
        }
        // 3.6.17 (Phase 1130) — the platform's own colour picker. This floor has no picker to
        // open, so it renders the one thing it can render faithfully: the swatch the value names,
        // beside the value itself. The value is `#rrggbb` and case is PRESERVED rather than
        // normalised, so the hex is printed as authored.
        //
        // NON-WRITABLE BY CONSTRUCTION: there is no picker to return a value from.
        is ColorField -> {
            val hex = ctx.resolve(kind.value)
            Column {
                Text(label, fontSize = 12.sp, color = Color.Gray)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CBox(
                        Modifier
                            .size(14.dp)
                            .background(swatchColor(hex), RoundedCornerShape(3.dp))
                            .border(1.dp, Color(0xFFBBBBBB), RoundedCornerShape(3.dp)),
                    )
                    Text(hex.ifEmpty { "—" }, fontSize = 12.sp)
                }
            }
        }
        is SliderField -> {
            var v by remember { mutableStateOf(ctx.resolveDouble(kind.value, kind.min).toFloat()) }
            val key = stateKeyOf(kind.value)
            val unitSuffix = kind.unit?.let { " $it" }.orEmpty()
            Column {
                Text("$label: $v$unitSuffix", fontSize = 12.sp)
                Slider(
                    value = v.coerceIn(kind.min.toFloat(), kind.max.toFloat()),
                    onValueChange = { v = it; if (key != null) sink?.writeBack(key, it.toDouble()) },
                    valueRange = kind.min.toFloat()..kind.max.toFloat(),
                )
            }
        }
        is CurveField -> {
            val summary = ctx.resolve(kind.value).ifEmpty { "—" }
            Text("$label (${kind.method.wire}): $summary", fontSize = 12.sp, color = Color.Gray)
        }
    }
}

/**
 * The colour a `#rgb` / `#rrggbb` value names, or a neutral placeholder where it names no literal
 * colour. Inventing a colour for a value this surface cannot read would be a claim about the
 * document rather than a rendering of it — the same honesty rule the drawing surface applies.
 */
private fun swatchColor(value: String): Color {
    val text = value.trim()
    if (!text.startsWith("#")) return Color(0xFFDDDDDD)
    val digits = text.drop(1)
    fun nibble(c: Char): Int? = c.digitToIntOrNull(16)
    return when (digits.length) {
        3 -> {
            val r = nibble(digits[0]) ?: return Color(0xFFDDDDDD)
            val g = nibble(digits[1]) ?: return Color(0xFFDDDDDD)
            val b = nibble(digits[2]) ?: return Color(0xFFDDDDDD)
            Color(r * 17, g * 17, b * 17)
        }
        6 -> {
            val comps = (0 until 6 step 2).map { i ->
                val hi = nibble(digits[i]) ?: return Color(0xFFDDDDDD)
                val lo = nibble(digits[i + 1]) ?: return Color(0xFFDDDDDD)
                hi * 16 + lo
            }
            Color(comps[0], comps[1], comps[2])
        }
        else -> Color(0xFFDDDDDD)
    }
}

/**
 * The upload floor: a labelled, enablement-aware button and NO file picker.
 *
 * Phase 1548 — the two declared ceilings reach the render as VALUE-FREE read-markers, never as
 * numbers. [UploadCeilingMarkers] carries the whole reasoning; the short form is that this arm opens
 * no picker, so it enforces nothing, and a control captioned `max 5 MB` beside a button that admits
 * no file at all would promise a bound that is not there. An upload declaring neither ceiling
 * renders exactly as it did before this revision — the marker line is ABSENT, not empty.
 */
@Composable
private fun RenderFileUpload(k: FileUpload, ctx: BindingContext) {
    val markers = uploadCeilingMarkers(k)
    Column {
        OutlinedButton(onClick = {}, enabled = !ctx.resolveBool(k.disabled)) { Text(ctx.resolveText(k.label)) }
        markers.summary?.let { Text(it, fontSize = 11.sp, color = Color.Gray) }
    }
}

@Composable
private fun RenderButton(k: Button, style: SemanticStyle?, ctx: BindingContext) {
    val resolvedTheme = LocalFuaranResolvedTheme.current
    val enabled = !ctx.resolveBool(k.disabled)
    val label = ctx.resolveText(k.label)
    val sink = LocalActionSink.current
    val onClick: () -> Unit = { sink?.dispatch(k.onClick) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    if (resolvedTheme == null) {
        when (style?.appearance ?: Appearance.Outline) {
            Appearance.Solid -> M3Button(onClick = onClick, enabled = enabled, interactionSource = interactionSource) { Text(label) }
            Appearance.Plain -> TextButton(onClick = onClick, enabled = enabled, interactionSource = interactionSource) { Text(label) }
            Appearance.Auto, Appearance.Subtle, Appearance.Outline ->
                OutlinedButton(onClick = onClick, enabled = enabled, interactionSource = interactionSource) { Text(label) }
        }
        return
    }

    val runtime =
        RuntimeState(
            selection = SelectionState.Unselected,
            pointer =
                when {
                    isPressed -> PointerState.Pressed
                    isHovered -> PointerState.Hover
                    else -> PointerState.Rest
                },
            focus = if (isFocused) FocusState.FocusVisible else FocusState.Unfocused,
            availability = if (enabled) AvailabilityState.Enabled else AvailabilityState.Disabled,
        )
    val resolved = resolveNodeStateStyle("Button", style = style, runtime = runtime)
    val shape = RoundedCornerShape((resolvedTheme.spatial?.cornerRadiusPx?.toFloat() ?: 6f).dp)
    val borderWidth = (resolvedTheme.spatial?.borderWeightPx?.toFloat() ?: 1f).dp
    val fillColor = (resolved.fill as? ResolvedPaint.Solid)?.color?.toComposeColor() ?: Color.Transparent
    val inkColor = resolved.ink.toComposeColor()
    val borderStroke = (resolved.border as? ResolvedPaint.Solid)?.color?.toComposeColor()?.let { BorderStroke(borderWidth, it) }
    val focusModifier =
        resolved.focusRing?.let { ring ->
            Modifier.border(2.dp, ring.toComposeColor(), shape)
        } ?: Modifier

    M3Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = shape,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = fillColor,
                contentColor = inkColor,
                disabledContainerColor = fillColor,
                disabledContentColor = inkColor,
            ),
        border = borderStroke,
        contentPadding =
            if (resolved.concreteAppearance == ConcreteAppearance.Plain) {
                PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            } else {
                PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            },
        modifier = focusModifier,
    ) {
        Text(label, color = inkColor)
    }
}

@Composable
private fun RenderSelect(k: Select, ctx: BindingContext) {
    val currentDisplay =
        if (k.multiple) {
            k.values?.let { ctx.resolve(it) }.orEmpty()
        } else {
            k.value?.let { ctx.resolve(it) }.orEmpty()
        }
    val display = currentDisplay.ifEmpty { k.placeholder?.let { ctx.resolveText(it) }.orEmpty() }
    val sections =
        if (k.groups.isNotEmpty()) {
            selectOptionSections(ctx.resolveJson(k.source), k.groups)
        } else {
            emptyList()
        }
    Column {
        OutlinedTextField(
            value = display,
            onValueChange = {},
            label = { Text(ctx.resolveText(k.label)) },
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
        )
        sections.forEach { section ->
            section.label?.let { header ->
                Text(
                    header,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 4.dp).semantics { heading() },
                )
            }
            section.options.forEach { opt ->
                Text(
                    opt.label,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = if (section.label != null) 8.dp else 0.dp),
                )
            }
        }
    }
}

@Composable
private fun RenderFilters(k: Filters, ctx: BindingContext) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        k.items.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ctx.resolveText(item.label) + ": ", fontSize = 12.sp, color = Color.Gray)
                Text(item.name, fontSize = 12.sp)
            }
        }
    }
}

// --------------------------------------------------------------------------- //
// Visualisation
// --------------------------------------------------------------------------- //

@Composable
private fun RenderDataGrid(k: DataGrid, nodeId: String, ctx: BindingContext) {
    Column(Modifier.border(1.dp, Color(0xFFDDDDDD), RoundedCornerShape(4.dp)).padding(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            k.columns.forEach { col -> Text(col.label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
        }
        HorizontalDivider()
        val static = k.staticRows
        if (static != null) {
            // Phase 1855 (3.6.24 rule 2) — a static grid marks no row, whatever it declares; the
            // projection is consulted anyway so the rule has ONE statement rather than two.
            val markers = gridRowInteractivity(k, ResolvedRows.NotResolved).markers
            static.rows.forEachIndexed { i, row ->
                Row(
                    Modifier.interactiveRowMarker(markers[i]),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { cell -> Text(ctx.resolveText(cell), fontSize = 12.sp) }
                }
            }
        } else {
            // Phase 753 — data-bound rows, seeded by the host from the core's resolved-rows
            // hand-off. The outcomes render differently ON PURPOSE: an unresolved source is
            // not an empty grid, and showing "no data" for "not yet" is the failure this seam
            // exists to prevent.
            when (val resolved = ctx.rowsFor(nodeId)) {
                is ResolvedRows.Rows ->
                    if (resolved.rows.isEmpty()) {
                        Text("No rows", fontSize = 11.sp, color = Color.Gray)
                    } else {
                        // Phase 1855 (3.6.24 rule 1) — every bound row is marked iff the grid
                        // declares a row action.
                        val markers = gridRowInteractivity(k, resolved).markers
                        resolved.rows.forEachIndexed { i, row ->
                            Row(
                                Modifier.interactiveRowMarker(markers[i]),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                k.columns.forEach { col -> RenderGridCell(col, row, ctx) }
                            }
                        }
                    }
                ResolvedRows.NotResolved -> Text("Loading…", fontSize = 11.sp, color = Color.Gray)
                ResolvedRows.NoRowSource -> Text("(no row source)", fontSize = 11.sp, color = Color.Gray)
            }
        }
    }
}

/**
 * The interactive-row marker (WIRE_FORMAT.md 3.6.24, Phase 1855): a click action in the row's
 * semantics, which is how this surface says "this row can be activated". The action has NO handler
 * — the closure the document declared never crosses the wire — so it reports itself unhandled rather
 * than pretending to run one; what the marker states is the document's declaration, which is all
 * 3.6.24 has it claim. Which rows carry it is decided by [gridRowInteractivity], never here.
 */
private fun Modifier.interactiveRowMarker(marked: Boolean): Modifier =
    if (marked) this.semantics { onClick(label = null, action = null) } else this

/**
 * One grid cell: the column's kind decides the rendering, the row supplies the datum. An
 * **exhaustive `when` with no `else`**, so a new cell kind is a compile error here rather than
 * a silently blank cell.
 *
 * Closure-bearing kinds render their decoded-path floor (an unchecked box, a destination-less
 * link, a zero progress bar) rather than promising an interaction the wire cannot carry.
 */
@Composable
private fun RenderGridCell(col: GridColumn, row: JsonValue, ctx: BindingContext) {
    val value = col.field?.let { formatCellValue(projectRowFieldString(row, it), col.format) } ?: ""
    when (val kind = col.kind) {
        TextCell, NumericCell, DateCell -> Text(value, fontSize = 12.sp)
        // Inert: the write-back seam is a separate concern, so the value shows but does not
        // commit. An editable-looking control would promise an interaction that is not wired.
        EditableCell ->
            Text(
                value,
                fontSize = 12.sp,
                modifier =
                    Modifier.border(1.dp, Color(0xFFDDDDDD), RoundedCornerShape(3.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        // The `get` accessor is a closure, so a decoded tree carries no state: unchecked,
        // matching the other hosts' decoded-path floor.
        CheckboxCell -> Checkbox(checked = false, onCheckedChange = null)
        is ButtonCell -> TextButton(onClick = {}) { Text(ctx.resolveText(kind.label), fontSize = 12.sp) }
        is ButtonGroupCell ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                kind.labels.forEach { label -> TextButton(onClick = {}) { Text(ctx.resolveText(label), fontSize = 12.sp) } }
            }
        // `hrefFn` is a closure and never rides the wire, so the projected value is shown
        // link-styled without a destination — visible, not clickable.
        LinkCell -> Text(value, fontSize = 12.sp, color = tone(ToneVariant.Brand).accent, textDecoration = TextDecoration.Underline)
        // The closure pill: its tone is `(row) -> ToneVariant`, which the wire cannot carry, so
        // every row takes the default tone. That flatness is exactly the gap TonedPill closes.
        PillCell -> PillChip(value, tone(ToneVariant.Default))
        is TonedPillCell -> {
            // Phase 750 — the declarative twin. Deliberately the SAME chip as the closure arm
            // above: the wire variant exists to make the tone rule expressible, not to render
            // differently.
            val (label, pillTone) = tonedPillOf(row, kind.field, kind.map, kind.defaultTone)
            PillChip(label, tone(pillTone))
        }
        // The fraction accessor is a closure; a decoded tree reads 0.
        ProgressCell -> LinearProgressIndicator(progress = { 0f }, modifier = Modifier.width(48.dp))
        CustomCell -> Text("—", fontSize = 12.sp, color = Color.Gray)
    }
}

@Composable
private fun PillChip(label: String, swatch: ToneSwatch) {
    CBox(
        Modifier
            .background(swatch.container, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(label, fontSize = 12.sp, color = swatch.onContainer)
    }
}

@Composable
private fun RenderChart(k: Chart, ctx: BindingContext) {
    Card(Modifier.padding(2.dp)) {
        Column(Modifier.padding(8.dp)) {
            k.title?.let { Text(ctx.resolveText(it), fontWeight = FontWeight.SemiBold) }
            Text("${k.kind} chart · ${k.xField} × ${k.yFields.joinToString(",")}", fontSize = 12.sp, color = Color.Gray)
        }
    }
}
