# Changelog

## Unreleased

### Added (Phase 2131)

- `FuaranSession.dispatch`, `setDispatchPolicy` and `resolvedTreeJson`, with `DispatchPolicy` and
  `DispatchStep`: a control's action runs locally, in the Rust core. Default-deny: a session refuses
  every event until it declares a policy.
- `FuaranNativeBridge` gains `sessionDispatch`, `sessionSetDispatchPolicy` and
  `sessionResolvedTreeJson`, and `fuaran.h` the three entry points behind them. An implementation of
  that interface other than `NativeBridge` must add the three.

### Added (Phase 3163)

- Added §21.1 `ResolvedTheme` decoder and zero-math O(1) lookup table (`fuaran.ui.ResolvedTheme.kt`) with bounded §21.1 limits, 1-byte `ConcreteSurface` top-down propagation, `BoxSurfaceRules` / `AppearanceRules` `Auto` lowering, `ComponentStyleOverride`, and 5-layer runtime state cascade (`Selection < Validation < Pointer < Focus < Availability`).
- Added native `FuaranThemeSession` over the Rust C-ABI (`fuaran_theme_new`, `fuaran_theme_free`, `fuaran_theme_resolve_style` in `fuaran.h`, `fuaran_jni.c`, `FuaranNative.java`, `NativeBridge.kt`, and `Session.kt`).
- Wired `LocalFuaranResolvedTheme`, `LocalFuaranThemeMode`, and top-down `LocalFuaranSurface` through Compose `FuaranTheme`, `FuaranStyleResolver`, and `FuaranRenderer.kt` across `Box` landmarks, `Modal`, `Divider`, `Tabs`, `Button`, `Badge`, `Callout`, `Toast`, `Heading`, `Text`, `Link`, and `CodeBlock`.

### Changed (Phase 2574)

- Moved `corpus-pin.json` to `464683ca5bb6eb080152f365692921ee9cd8dec3` and regenerated all IDL-derived Kotlin types (`Model.generated.kt`, `Enums.generated.kt`, `NodeCategory.generated.kt`, `UnionTags.generated.kt`).
- Added `NodeKind.Text`, `NodeKind.Divider`, `Appearance`, `SurfaceRole`, `SelectOptionGroup` (`Select.groups`), `Embed.srcDoc` (with nullable `Embed.src`), `Box.themeScope`, `Box.keyBindings`, `ScrollArea.followEnd`, `FormFieldKind.Slider`, `FormFieldKind.Curve`, `Action.Choose`, `Action.Require`, `Chart.scale`/`withheldField`/`interval`/`sizeField`/`sortBy`/`pathField`, `ChartAnnotation.ReferenceLineX`, `Markdown.citations`, `StaticRows.citations`, `Fact.reference`, `DataGrid.editOpKey`, `Drawing.handles`/`manipulation` (with required `Drawing.style`), `Affordance`, `TextFormat.Password`, and `ValueFormat` `locale`/`decimals`.
- Applied §16 lenient lowering for retired `BoxRole` cases (`Card`, `Dashboard`, `Separator`) and retired per-spec visual fields (`Badge.variant`, `Button.variant`, `Heading.variant`, `Callout.tone`, `Fact.emphasis`/`tone`, `Icon.tone`, `LabelValueRow.emphasis`, `Metric.tone`/`weight`/`emphasis`, `Progress.tone`, `Toast.tone`) into `Node.style`.
- Updated the Compose renderer (`FuaranRenderer.kt`, `Theme.kt`, `Binding.kt`) to render `Text`, `Divider`, landmark `BoxRole`s, `Select.groups` as non-selectable section headers with options in `source` order and ungrouped remainder last, `SliderField`/`CurveField`, and semantic styling from `Node.style`.
- Fixed `.github/workflows/kotlin-ci.yml` (`kotlin-native` job) to check out the sibling `Fuaran-Core/fuaran-program-rs` repository required by `fuaran-rs`.

### Changed (Phase 2286)

- The JSON reader refuses two number tokens it read, both as `INVALID_JSON`: an overflowing exponent
  (`1e999`), which read as an infinity (WIRE_FORMAT.md §20.2 row 7, amended), and an integer token past
  2^53 that is not the canonical float layout of the double it reads as (`9007199254740993`), which
  read as the nearest double (§2 rule 5, amended). `1e-999` still reads as zero and
  `10000000000000000` still reads. This lands with the move of `corpus-pin.json` past the corpus
  commit that amends both rules: at an earlier pin the corpus still pins the old answers.

### Changed (Phase 2300, rule 1; Phase 1962)

- A field holding its declared default is omitted from the canonical form on every kind. Fifteen
  vocabulary rows moved to omit-at-default and the decoder restores each default when the member is
  absent: `Flex.wrap`, `Link.download`, `List.ordered`, `CodeBlock.lineNumbers`, `FormField.required`,
  `FileUpload.multiple` (`false`); `CodeBlock.copyable`, `Modal.dismissable` (`true`);
  `CodeBlock.highlightLines` (empty); `Heading.variant` (`Standard`), `Image.variant` (`Default`),
  `Badge.variant` (`Neutral`), `Button.variant` (`Secondary`), `SegmentedChoice.orientation`
  (`Horizontal`); `Stepper.activeStep` (`Static 0`, the `Tabs.activeIndex` shape, declared in the
  dialect). An explicit default on the wire is still read. The generated model, enums, union tags and
  categories were regenerated from the corpus IDL; `corpus-pin.json` moves to the corpus commit that
  carries the change.
- A multi-select `Select` carries `values` and no `value`: `Select.value` is nullable, a single-select
  document without it is refused (`MISSING_FIELD` at `$.kind.value`), and a multi-select document
  carrying one is read with the `value` dropped. `Select.multiple` is an ordinary optional member read
  as authored (`nodes/select-multiple-false.json`). A consumer that read `value` as non-null handles
  `null`.

### Added (Phase 2331)

The model now carries every wire data field the vocabulary declares. New properties, each appended
at the END of its type's constructor:

- `Chart`: `valueFormat: NumberFormat?`, `xTitle: TextSource?`, `yTitle: TextSource?`,
  `subtitle: TextSource?`, `legendPosition: ChartLegendPosition?`, `dataLabels: ChartDataLabels?`,
  `xScale: ChartXScale?` — with the new enums `ChartLegendPosition`, `ChartDataLabels`, `ChartXScale`.
- `DataGrid`: `reorderable: Boolean = false`, `windowStateKey: String?`, `rowTotal: Binding?`.
- `GridColumn`: `sortable: Boolean?`, `editable: Boolean?`.
- `DrawStyle`: `rotation: Double?`, `tip: TextSource?`.

Each new parameter has a default (`null`, or `false` for `reorderable`), so positional and named
calls keep compiling. The JVM constructor signature of each grown data class gains trailing
parameters, so a binary consumer must recompile. The Compose renderer does not yet show these
members; `docs/RENDER-PROJECTION.md` ("Carried but not rendered") lists why.

### Changed (Phase 2331)

- Union dispatch in the decoder reads every `$type` through a generated per-union case-tag set and
  an `else`-free `when`, so a union case added to the vocabulary is a compile error until decoded.
  A mechanism change only: the same documents decode, and the same ones are refused with the same
  code at the same path.
- `MountDirection.InOnly` is no longer accepted by the decoder: a document whose
  `channel.direction` is `"InOnly"` is refused with `UNKNOWN_DU_CASE` at `$.kind.channel.direction`,
  as for any direction the language does not have. The constant itself stays until Phase 2303's
  breaking cut.
