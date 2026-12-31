# Stability record — fuaran-kt

This file records each change to what this surface ACCEPTS or REFUSES on the wire, so a consumer
reading a version can tell what adopting it costs. fuaran-kt is a native Kotlin surface over the Rust
reference core: a decode-only render projection, never a conformant host, so each entry is a change
to the projection's accept set, stated against the corpus revision it adopts.

## Unreleased

### Local dispatch through the Rust core (Phase 2131)

- **Additive (C-ABI / JNI / Kotlin):** `FuaranSession.dispatch`, `setDispatchPolicy` and
  `resolvedTreeJson`. Nothing this surface decodes changes. `FuaranNativeBridge` gains three members,
  as it did at Phase 3163, so another implementation of that interface must add them.

### Native `ResolvedTheme` lookup & C-ABI / JNI surface (Phase 3163)

- **Additive (C-ABI / JNI / Kotlin):** Added §21.1 `ResolvedTheme` JSON decoder (`fuaran.ui.ResolvedTheme`, bounded by `MAX_DOCUMENT_BYTES = 33,554,432` and `WireLimits`), 1-byte `ConcreteSurface` (`Canvas | Region | Sunken | Chrome | Overlay`), `ConcreteAppearance`, `SurfacePolarity`, `ThemeMode`, O(1) `(ThemeMode, ConcreteSurface, ToneVariant, ConcreteAppearance)` slot lookup, `BoxSurfaceRules` / `AppearanceRules` `Auto` lowering, `ComponentStyleOverride`, and 5-layer runtime state resolution (`Selection < Validation < Pointer < Focus < Availability`). Added `FuaranNative.themeNew` / `themeFree` / `themeResolveStyle` (`FuaranNativeBridge`, `NativeBridge`, `FuaranThemeSession`, `fuaran_jni.c`, byte-parity copy of `fuaran.h`) and Compose `LocalFuaranResolvedTheme` / `LocalFuaranSurface` propagation in `fuaran-renderer`. Zero wire decode breaking changes.

### The corpus pin moves to `464683ca5bb6eb080152f365692921ee9cd8dec3` (Phase 2574)

`corpus-pin.json` moves from `8b71a3ea` to `464683ca5bb6eb080152f365692921ee9cd8dec3` across six vocabulary revisions:

- **D78 / §16 container role & node vocabulary.** `BoxRole` narrows to the seven landmark roles (`Group`, `Section`, `Main`, `Navigation`, `Aside`, `Header`, `Footer`); retired roles `Card`, `Dashboard`, and `Separator` lower leniently on decode (`Card` -> `Section` + `SurfaceRole.Region`/`Appearance.Outline` lifted onto `Node.style`; `Dashboard` -> `Section` + `AutoLayout`; `Separator` -> `Divider`). Added `NodeKind.Divider` and `NodeKind.Text`, plus `Appearance` and `SurfaceRole` on `SemanticStyle`.
- **D79 / §16 retired per-spec visual fields.** Removed `BadgeVariant`, `ButtonVariant`, `HeadingVariant` and the per-spec visual styling properties (`Badge.variant`, `Button.variant`, `Heading.variant`, `Callout.tone`, `Fact.emphasis`/`tone`, `Icon.tone`, `LabelValueRow.emphasis`, `Metric.tone`/`weight`/`emphasis`, `Progress.tone`, `Toast.tone`). Incoming documents carrying them validate at their wire paths and lift onto `Node.style` when the corresponding `style` axis is unset/default.
- **Additional vocabulary & validation rules.** Added `Select.groups` (`SelectOptionGroup`), `Button.affordance` / `Select.affordance` / `FormField.affordance`, `Box.themeScope` / `Box.keyBindings` (`BoxKey`), `ScrollArea.followEnd`, `Embed.srcDoc` (mutually exclusive with nullable `Embed.src`), `Markdown.citations`, `StaticRows.citations`, `Fact.reference`, `DataGrid.editOpKey` (plus near-misses `export`/`exportable_csv`/`downloadable`), `Drawing.handles` / `Drawing.manipulation` (with required `Drawing.style`), `FormFieldKind.Slider` and `FormFieldKind.Curve`, `Action.Choose` / `Action.Require`, `Chart.scale` / `withheldField` / `interval` / `sizeField` / `sortBy` / `pathField` / `ReferenceLineX`, `TextFormat.Password`, `ValueFormat` optional `locale` and currency `decimals`, signed 32-bit int validation on `Transform` `"int"` columns, and `MAX_NODE_DEPTH` (24) nesting bounds on recursive `Binding` and `Shape.Group` chains.

### The corpus pin moves to `8b71a3ea0c678159aabeceb516fb8b6a8c7daa07` (Phase 2411)

`corpus-pin.json` moves past the corpus commits of Phase 2286 and Phase 2206. Both answers below land
with it, because at the earlier pin the corpus still pinned the old ones.

- **Narrower number acceptance (Phase 2286).** The JSON reader refuses, as `INVALID_JSON`, an
  overflowing exponent (`1e999`), which used to read as an infinity, and an integer token past 2^53
  that is not the canonical float layout of the double it reads as (`9007199254740993`), which used to
  read as the nearest double. `1e-999` still reads as zero. Class: narrowing; a document carrying
  either token was already malformed under WIRE_FORMAT.md section 20.2 row 7 and section 2 rule 5 as
  amended.
- **The timestamp unit (Phase 2206).** An embedded `Transform` source stays held raw, but the
  projection now checks its declared column types and its timestamp cells (WIRE_FORMAT.md section
  3.6.25): a column type outside `int`, `float`, `bool`, `string`, `date`, `timestamp`,
  `timestamp_ms`, `timestamp_us`, `timestamp_ns` is refused; a present timestamp cell must be canonical
  instant text with a fraction no finer than its unit, or a whole epoch number below 9e15 in magnitude
  read in the column's unit, naming an instant in the years 0000-9999. Every such refusal is
  `WRONG_TYPE` at the Transform's `.source` path. Class: additive for the three sub-second tags (they
  were held raw, never refused), and narrowing for malformed timestamp cells, which were held raw
  unchecked.
