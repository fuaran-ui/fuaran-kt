// SPDX-License-Identifier: Apache-2.0
// Copyright Diametrical Ltd.
package fuaran.ui

import fuaran.testing.WireCorpus
import java.io.File

/**
 * The corpus conformance harness.
 *
 * Three families, all hard-failing, plus the URL-floor checks:
 *
 *  * **node-round-trip** — every fixture decodes into the sealed model with **zero
 *    fallback-arm hits** (an unmodelled `$type` throws [FuaranDecodeException]; there is no
 *    catch-all producing a generic node). Coverage is reported per [NodeKind] discriminator.
 *  * **lenient-accept** — every 16 / 3.6 shorthand, field alias, enum alias and shape
 *    coercion. Being *stricter* than the language is an availability defect, not a safe
 *    default, and a model's first guess is exactly the spelling these fixtures pin.
 *  * **reject** — every malformed fixture must fail with the canonical code and a `$`-rooted
 *    path prefix. A decode that SUCCEEDS is the hard failure.
 *
 * The harness locates the corpus through the one locator, [WireCorpus] (Phase 2301), and reads
 * `manifest.json` — the authoritative fixture enumeration. The corpus is REQUIRED: an absent one
 * fails the run naming every path tried, and so does a family that enumerates zero fixtures — a
 * leg that quietly checked nothing is the failure shape worth catching explicitly.
 *
 * This is a plain-JVM `main`-driven runner rather than a Gradle/JUnit launch: the repo
 * builds with a bare `kotlinc`, no artefact resolution, and the exit code is the gate.
 */

/** The `Static` payload of a `Binding<string>` slot, or null when it is any other form. */
private fun staticString(b: Binding?): String? = ((b as? StaticBinding)?.value as? JsonString)?.value

/** The `Static` payload of a `Binding<bool>` slot, or null when it is any other form. */
private fun staticBool(b: Binding?): Boolean? = ((b as? StaticBinding)?.value as? JsonBool)?.value

private class Runner {
    var passed = 0
    var failed = 0
    val failures = mutableListOf<String>()

    fun check(name: String, body: () -> Unit) {
        try {
            body()
            passed++
        } catch (e: Throwable) {
            failed++
            failures.add("$name — ${e::class.simpleName}: ${e.message}")
        }
    }
}

private data class Fixture(
    val id: String,
    val kind: String,
    val decoder: String,
    val inputFile: String,
    val expectedErrorCode: String?,
    val expectedPath: String?,
)

private fun manifestFixtures(manifestJson: String): List<Fixture> {
    val root = Json.parse(manifestJson) as JsonObject
    val fixtures = (root["fixtures"] as JsonArray).items
    val out = mutableListOf<Fixture>()
    for (f in fixtures) {
        val o = f as JsonObject
        out.add(
            Fixture(
                id = (o["id"] as? JsonString)?.value ?: "?",
                kind = (o["kind"] as? JsonString)?.value ?: continue,
                decoder = (o["decoder"] as? JsonString)?.value ?: continue,
                inputFile = (o["inputFile"] as? JsonString)?.value ?: continue,
                expectedErrorCode = (o["expectedErrorCode"] as? JsonString)?.value,
                expectedPath = (o["expectedPath"] as? JsonString)?.value,
            ),
        )
    }
    return out
}

fun main() {
    // The corpus is REQUIRED: the one locator throws, naming what it tried, when there is none.
    val corpus = WireCorpus.root()
    println("Corpus: ${corpus.absolutePath}")
    val manifest = File(corpus, "manifest.json").readText()
    val all = manifestFixtures(manifest)
    val nodeFixtures = all.filter { it.decoder == "node" && it.kind == "node-round-trip" }
    val runner = Runner()
    val coverage = sortedMapOf<String, Int>()

    for (fx in nodeFixtures) {
        runner.check("node-round-trip/${fx.id}") {
            val json = File(corpus, fx.inputFile).readText()
            val node = decodeNode(json)
            // Touch the exhaustive dispatch spine so every decoded kind is classified with no `else`.
            val category = node.kind.category()
            val disc = node.kind.discriminator()
            coverage[disc] = (coverage[disc] ?: 0) + 1
            if (category !in NodeCategory.entries) error("uncategorised kind $disc")
        }
    }

    // ----------------------------------------------------------------------- //
    // The LENIENT-ACCEPT leg (WIRE_FORMAT 16 + 3.6)
    // ----------------------------------------------------------------------- //
    //
    // This family exists because a host that skips it "can pass certification while
    // diverging, which is precisely what this family exists to prevent" (WIRE_FORMAT). This
    // harness ran the node-round-trip family ALONE, so every field alias, enum alias and
    // shape coercion in the corpus went unchecked here while being certified on every other
    // host — and a model's first guess is precisely the spelling these fixtures pin. Being
    // stricter than the language is not a safe default; it is an availability defect that
    // presents to the user as the surface rejecting a tree the language accepts.
    val lenientFixtures = all.filter { it.decoder == "node" && it.kind == "lenient-accept" }
    for (fx in lenientFixtures) {
        runner.check("lenient-accept/${fx.id}") {
            val json = File(corpus, fx.inputFile).readText()
            val node = decodeNode(json)
            val disc = node.kind.discriminator()
            coverage[disc] = (coverage[disc] ?: 0) + 1
        }
    }

    // ----------------------------------------------------------------------- //
    // The REJECT leg — the negative half of the decode contract
    // ----------------------------------------------------------------------- //
    //
    // A decoder that accepts every valid tree AND accepts malformed ones is not lenient: it
    // hands the embedding app typed slots that do not mean what their types say, and nothing
    // in the render path would ever notice.
    //
    // Path matching is by PREFIX, mirroring the reference host's own reject leg: a
    // discriminator refusal legitimately reports at `<path>.$type` where the corpus records
    // `<path>`, so equality would fail a correct message.
    //
    // TWO DOCUMENTED EXCLUSIONS, neither a filter over the family — both a decoder that does
    // not exist on this surface:
    //
    //   * `decoder == "op"` fixtures. There is no `TreeOp` decoder here at all; the core owns
    //     apply and mutation, and a render projection never sees an op.
    //   * the `envelope-reject` family (a separate manifest kind). It asserts FOREIGN_PROFILE
    //     — versioning-envelope negotiation, a codec-host obligation this decode-only surface
    //     does not carry and does not model.
    val rejectFixtures = all.filter { it.decoder == "node" && it.kind == "reject" }
    for (fx in rejectFixtures) {
        runner.check("reject/${fx.id}") {
            val json = File(corpus, fx.inputFile).readText()
            val expectedCode = fx.expectedErrorCode ?: ""
            val expectedPath = fx.expectedPath ?: "$"
            val e =
                try {
                    decodeNode(json)
                    error("decode ACCEPTED a malformed input (expected $expectedCode at $expectedPath)")
                } catch (e: FuaranDecodeException) {
                    e
                }
            if (e.code != expectedCode) {
                error("wrong code — expected $expectedCode, got ${e.code} at ${e.path}: ${e.detail}")
            }
            if (!e.path.startsWith(expectedPath)) {
                error("wrong path — expected prefix $expectedPath, got ${e.path}")
            }
        }
    }

    // Default-deny proof: an unmodelled node kind must raise WRONG_NODE_KIND, never a fallback node.
    runner.check("default-deny/unknown-node-kind-throws") {
        val ok =
            try {
                decodeNode("{\"id\":\"x\",\"kind\":{\"\$type\":\"NotAKind\"}}")
                false
            } catch (e: FuaranDecodeException) {
                e.code == FuaranDecodeException.WRONG_NODE_KIND
            }
        if (!ok) error("expected WRONG_NODE_KIND for an unmodelled node kind")
    }
    // Default-deny proof: an unmodelled nested DU case must raise UNKNOWN_DU_CASE.
    runner.check("default-deny/unknown-binding-case-throws") {
        val ok =
            try {
                decodeNode("{\"id\":\"x\",\"kind\":{\"\$type\":\"Sparkline\",\"source\":{\"\$type\":\"Nope\"}}}")
                false
            } catch (e: FuaranDecodeException) {
                e.code == FuaranDecodeException.UNKNOWN_DU_CASE
            }
        if (!ok) error("expected UNKNOWN_DU_CASE for an unmodelled binding case")
    }
    // Empty-id proof.
    runner.check("default-deny/empty-node-id-throws") {
        val ok =
            try {
                decodeNode("{\"id\":\"\",\"kind\":{\"\$type\":\"Markdown\",\"text\":{\"\$type\":\"Literal\",\"text\":\"x\"}}}")
                false
            } catch (e: FuaranDecodeException) {
                e.code == FuaranDecodeException.EMPTY_NODE_ID
            }
        if (!ok) error("expected EMPTY_NODE_ID for an empty id")
    }

    // Phase 745 — the DateRange lenient spellings. Written when this harness ran the
    // node-round-trip family ONLY and the corpus's `lenient-daterange-*` fixtures were
    // therefore unreachable here. The lenient leg above now runs them, so these are no
    // longer the only coverage — they are kept because they assert the stronger property
    // the corpus leg does not: that all three spellings normalise to the SAME canonical
    // bare `{from, to}` pair, not merely that each decodes.
    fun dateRangeForm(valueJson: String): String =
        "{\"id\":\"f\",\"kind\":{\"\$type\":\"Form\",\"fields\":[{\"id\":\"stay\",\"kind\":{\"\$type\":\"DateTimeRange\"," +
            "\"value\":$valueJson,\"variant\":\"Date\"},\"label\":\"Stay\",\"required\":false}]," +
            "\"onSubmit\":{\"\$type\":\"Dispatch\"},\"submitLabel\":\"Book\"}}"

    fun decodedPair(valueJson: String): Pair<String, String> {
        val node = decodeNode(dateRangeForm(valueJson))
        val field = (node.kind as Form).fields.single()
        val binding = (field.kind as DateTimeRangeField).value
        val pair = (binding as StaticBinding).value as JsonObject
        return (pair["from"] as JsonString).value to (pair["to"] as JsonString).value
    }

    val canonicalPair = "2026-03-01" to "2026-03-08"
    runner.check("lenient/daterange-canonical-bare-object") {
        val got = decodedPair("{\"from\":\"2026-03-01\",\"to\":\"2026-03-08\"}")
        if (got != canonicalPair) error("expected $canonicalPair, got $got")
    }
    runner.check("lenient/daterange-bare-array") {
        val got = decodedPair("[\"2026-03-01\",\"2026-03-08\"]")
        if (got != canonicalPair) error("bare [from, to] array must normalise to the canonical pair; got $got")
    }
    runner.check("lenient/daterange-static-envelope") {
        val got = decodedPair("{\"\$type\":\"Static\",\"value\":{\"from\":\"2026-03-01\",\"to\":\"2026-03-08\"}}")
        if (got != canonicalPair) error("Static-enveloped pair must normalise to the canonical pair; got $got")
    }
    // The ordered-pair rule (WIRE_FORMAT: ordinal compare, no date parsing).
    runner.check("default-deny/daterange-unordered-throws") {
        val ok =
            try {
                decodedPair("{\"from\":\"2026-03-08\",\"to\":\"2026-03-01\"}")
                false
            } catch (e: FuaranDecodeException) {
                e.code == FuaranDecodeException.WRONG_TYPE
            }
        if (!ok) error("expected WRONG_TYPE for a literal pair whose from sorts after its to")
    }

    // Phase 750 — the TonedPill cell, the first cell kind this projection carries a
    // PAYLOAD for. The node-round-trip family above proves the canonical fixture
    // decodes without a fallback hit, but a coverage walk asks "did it decode", not
    // "did it decode CORRECTLY". The lenient and reject legs above now run the corpus's
    // `lenient-tonedpill-*` fixtures and its reject, so these are no longer the only
    // coverage — they are kept for the same reason as the DateRange block above: they
    // assert the decoded VALUE, which a coverage walk never does.
    fun tonedPillColumn(kindJson: String): String =
        "{\"id\":\"g1\",\"kind\":{\"\$type\":\"DataGrid\",\"columns\":[{\"field\":\"status\"," +
            "\"kind\":$kindJson,\"label\":\"Status\"}]," +
            "\"source\":{\"\$type\":\"Static\",\"value\":\"<opaque>\"}}}"

    fun decodedCell(kindJson: String): CellKind =
        ((decodeNode(tonedPillColumn(kindJson)).kind) as DataGrid).columns.single().kind

    val warningOnDelayed = TonedPillCell("status", mapOf("Delayed" to ToneVariant.Warning))
    // All three tone-map field names, INCLUDING `tones` — the corpus fixture exercises
    // `toneMap` only, so a host that wired just the one it was shown is non-conformant
    // in a way no fixture would catch.
    for (alias in listOf("map", "toneMap", "tones")) {
        runner.check("lenient/tonedpill-$alias-alias") {
            val got = decodedCell("{\"\$type\":\"TonedPill\",\"field\":\"status\",\"$alias\":{\"Delayed\":\"Warning\"}}")
            if (got != warningOnDelayed) error("`$alias` must normalise to the canonical map; got $got")
        }
    }
    runner.check("lenient/tonedpill-pill-tag") {
        // The §16 coercion: a `Pill` tag CARRYING a tone map is the declarative case.
        val got = decodedCell("{\"\$type\":\"Pill\",\"field\":\"status\",\"map\":{\"Delayed\":\"Warning\"}}")
        if (got != warningOnDelayed) error("a Pill-tagged tone map must coerce to TonedPill; got $got")
    }
    runner.check("lenient/tonedpill-closure-pill-untouched") {
        // The other half of that coercion: it keys off the tone map, so an ordinary
        // closure `Pill` — which can never carry one — is left alone.
        val got = decodedCell("{\"\$type\":\"Pill\",\"labelFn\":\"<closure>\",\"toneFn\":\"<closure>\"}")
        if (got != PillCell) error("a closure Pill must stay PillCell; got $got")
    }
    runner.check("lenient/tonedpill-tone-aliases-inside-the-map") {
        val got =
            decodedCell(
                "{\"\$type\":\"TonedPill\",\"field\":\"s\",\"map\":{\"a\":\"Danger\",\"b\":\"Positive\",\"c\":\"Neutral\"}}",
            )
        val want =
            TonedPillCell(
                "s",
                mapOf("a" to ToneVariant.Critical, "b" to ToneVariant.Success, "c" to ToneVariant.Default),
            )
        if (got != want) error("the 3.6 tone aliases must apply inside the map; got $got")
    }
    runner.check("lenient/tonedpill-default-restores-the-identity") {
        // Absent, and an aliased `Neutral` (which normalises to Default) — both restore
        // the identity tone the wire omits.
        for (given in listOf("", "\"default\":\"Neutral\",")) {
            val got = decodedCell("{\"\$type\":\"TonedPill\",$given\"field\":\"s\",\"map\":{\"a\":\"Info\"}}")
            val want = TonedPillCell("s", mapOf("a" to ToneVariant.Info))
            if (got != want) error("`$given` must restore the identity default; got $got")
        }
        val kept = decodedCell("{\"\$type\":\"TonedPill\",\"default\":\"Subdued\",\"field\":\"s\",\"map\":{\"a\":\"Info\"}}")
        if (kept != TonedPillCell("s", mapOf("a" to ToneVariant.Info), ToneVariant.Subdued)) {
            error("a real default must survive; got $kept")
        }
    }
    runner.check("default-deny/tonedpill-unknown-tone-is-didactic") {
        val e =
            try {
                decodedCell("{\"\$type\":\"TonedPill\",\"field\":\"status\",\"map\":{\"Delayed\":\"Urgent\"}}")
                error("expected a refusal for a tone-map value outside ToneVariant")
            } catch (e: FuaranDecodeException) {
                e
            }
        if (e.code != FuaranDecodeException.UNKNOWN_DU_CASE) error("expected UNKNOWN_DU_CASE, got ${e.code}")
        // The offending KEY, not merely the map — "one of your tones is wrong" is not
        // an actionable report when the map has nine entries.
        if (e.path != "\$.kind.columns[0].kind.map.Delayed") error("expected the offending key's path, got ${e.path}")
        val message = e.message ?: ""
        if (!message.contains("Delayed") || !message.contains("Urgent")) {
            error("the message must name the offending key and value; got $message")
        }
        // All seven legal names, so the author can fix it from the message alone.
        for (tone in ToneVariant.entries) {
            if (!message.contains(tone.name)) error("the message must teach ${tone.name}; got $message")
        }
    }
    runner.check("default-deny/tonedpill-requires-field-and-map") {
        for ((kindJson, wantPath) in
            listOf(
                "{\"\$type\":\"TonedPill\",\"map\":{\"a\":\"Info\"}}" to "\$.kind.columns[0].kind.field",
                "{\"\$type\":\"TonedPill\",\"field\":\"s\"}" to "\$.kind.columns[0].kind.map",
            )
        ) {
            val e =
                try {
                    decodedCell(kindJson)
                    error("expected MISSING_FIELD for $kindJson")
                } catch (e: FuaranDecodeException) {
                    e
                }
            if (e.code != FuaranDecodeException.MISSING_FIELD) error("expected MISSING_FIELD, got ${e.code}")
            if (e.path != wantPath) error("expected $wantPath, got ${e.path}")
        }
    }

    // ----------------------------------------------------------------------- //
    // The §21 RESOURCE LIMITS — the host-local half
    // ----------------------------------------------------------------------- //
    //
    // The corpus pins three of the five bounds (node depth past the limit, node depth AT
    // the limit, and the syntactic boundary from both sides). The two LINEAR limits stay
    // host-local by the corpus's own decision: committing a megabyte of "aaaa…" to a
    // shared repository to assert one integer comparison is a poor trade, and unlike the
    // depth bounds they are not a recursion hazard. So they are asserted here, generated
    // from a rule rather than stored — as every ported host does.
    //
    // The boundary cases matter more than the breaches. A guard one level too TIGHT
    // refuses a document every host must accept, and a refusal-only family passes
    // throughout that defect.
    // Built from the inside out, the same rule the corpus's stored depth fixtures follow:
    // n levels of `Box`, the innermost carrying no children. One tree level is three JSON
    // levels here (the node object, its `children` array, the child object), which is why
    // the node-axis cases below stay well under the syntactic bound — otherwise a
    // node-depth assertion could be satisfied by the syntactic guard firing first, and
    // would pass while the node guard did nothing.
    fun nestedNodes(n: Int): String {
        // A `Box` needs `role` AND `layout` before it is a valid node — omit them and the
        // decoder refuses on shape at the innermost level, which measures nothing about
        // depth while looking exactly like a depth failure.
        val tail = "],\"layout\":{\"\$type\":\"Flex\",\"direction\":\"Vertical\",\"wrap\":false},\"role\":\"Group\"}}"
        var inner = ""
        for (i in n - 1 downTo 0) {
            inner = "{\"id\":\"n$i\",\"kind\":{\"\$type\":\"Box\",\"children\":[$inner$tail"
        }
        return inner
    }

    fun limitCodeOf(json: String): String =
        try {
            decodeNode(json)
            "ACCEPTED"
        } catch (e: FuaranDecodeException) {
            e.code
        }

    runner.check("limits/node-depth-at-the-limit-decodes") {
        // Rule 1, and the half hosts actually fail: two of the codec hosts aborted the
        // process on exactly this document.
        decodeNode(nestedNodes(WireLimits.MAX_NODE_DEPTH))
    }
    runner.check("limits/node-depth-one-past-the-limit-is-refused") {
        val got = limitCodeOf(nestedNodes(WireLimits.MAX_NODE_DEPTH + 1))
        if (got != FuaranDecodeException.LIMIT_EXCEEDED) error("expected LIMIT_EXCEEDED, got $got")
    }
    runner.check("limits/a-deep-tree-is-a-limit-breach-not-invalid-json") {
        // The distinction the format is explicit about: the input is well-formed and
        // merely too large to walk, so INVALID_JSON is an actively wrong diagnosis.
        // All three stay under the SYNTACTIC bound (3 JSON levels per tree level), so
        // each one is genuinely the node guard answering.
        for (n in listOf(25, 40, 80)) {
            val got = limitCodeOf(nestedNodes(n))
            if (got != FuaranDecodeException.LIMIT_EXCEEDED) error("depth $n: expected LIMIT_EXCEEDED, got $got")
        }
    }
    runner.check("limits/bare-nesting-at-the-syntactic-limit-fails-on-SHAPE") {
        // Exactly MAX_JSON_DEPTH levels: not a valid node, so it must fail — but on
        // shape, NOT as a limit breach. A guard one level too tight answers
        // LIMIT_EXCEEDED here, which is the off-by-one that made the host family
        // disagree at this boundary.
        val doc = "[".repeat(WireLimits.MAX_JSON_DEPTH) + "]".repeat(WireLimits.MAX_JSON_DEPTH)
        val got = limitCodeOf(doc)
        if (got != FuaranDecodeException.WRONG_TYPE) error("expected WRONG_TYPE (a shape failure), got $got")
    }
    runner.check("limits/bare-nesting-one-past-the-syntactic-limit-is-refused") {
        val n = WireLimits.MAX_JSON_DEPTH + 1
        val got = limitCodeOf("[".repeat(n) + "]".repeat(n))
        if (got != FuaranDecodeException.LIMIT_EXCEEDED) error("expected LIMIT_EXCEEDED, got $got")
    }
    runner.check("limits/genuinely-malformed-input-is-still-INVALID_JSON") {
        // The other direction: adding the limit codes must not turn a syntax error into
        // a limit report.
        val got = limitCodeOf("{\"id\":\"x\",")
        if (got != FuaranDecodeException.INVALID_JSON) error("expected INVALID_JSON, got $got")
    }
    runner.check("limits/a-string-at-the-limit-is-accepted-and-one-past-it-is-refused") {
        val atMax = "\"" + "a".repeat(WireLimits.MAX_STRING_LENGTH) + "\""
        // A bare string is not a node, so the ACCEPTED case still fails — on shape.
        val at = limitCodeOf(atMax)
        if (at != FuaranDecodeException.WRONG_TYPE) error("a string at the limit must pass the reader; got $at")
        val past = limitCodeOf("\"" + "a".repeat(WireLimits.MAX_STRING_LENGTH + 1) + "\"")
        if (past != FuaranDecodeException.LIMIT_EXCEEDED) error("expected LIMIT_EXCEEDED, got $past")
    }
    runner.check("limits/an-over-long-array-is-refused") {
        val doc = "[" + "1,".repeat(WireLimits.MAX_ARRAY_LENGTH) + "1]"
        val got = limitCodeOf(doc)
        if (got != FuaranDecodeException.LIMIT_EXCEEDED) error("expected LIMIT_EXCEEDED, got $got")
    }
    runner.check("limits/a-refused-decode-does-not-poison-the-next") {
        // The counters are decremented in `finally` precisely so a refusal leaves no
        // residue. Without that, each refused decode would tighten the budget until a
        // valid tree was refused too — and the corpus, which decodes hundreds of trees in
        // one process, would fail somewhere far from the cause.
        repeat(50) { limitCodeOf(nestedNodes(WireLimits.MAX_NODE_DEPTH + 5)) }
        decodeNode(nestedNodes(WireLimits.MAX_NODE_DEPTH))
    }
    runner.check("limits/concurrent-decodes-do-not-share-counters") {
        // decodeNode is public library API, so concurrent decode is expected usage. If
        // the counters were shared state rather than thread-locals this asserts on the
        // RESULT rather than on the absence of a race report — a mis-bounded decode shows
        // up as a valid tree refused, which is the damage that matters.
        val ok = nestedNodes(WireLimits.MAX_NODE_DEPTH)
        val over = nestedNodes(WireLimits.MAX_NODE_DEPTH + 1)
        val problems = java.util.Collections.synchronizedList(mutableListOf<String>())
        val threads =
            (0 until 4).map { t ->
                Thread {
                    repeat(40) {
                        if (limitCodeOf(ok) != "ACCEPTED") problems.add("thread $t: a tree at the limit was refused")
                        if (limitCodeOf(over) != FuaranDecodeException.LIMIT_EXCEEDED) {
                            problems.add("thread $t: a tree past the limit was not refused")
                        }
                    }
                }
            }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        if (problems.isNotEmpty()) error(problems.first())
    }

    // The two VALUE bounds (21.8, 21.9) — bounds on what a document NAMES rather than on the
    // shape of a walk, so each sits at the slot that reads it rather than on the node axis
    // above. The corpus pins both sides of each, so what is asserted HERE is only what those
    // vectors structurally cannot reach: that the expression budget is per EXPRESSION and not
    // per pipeline, that it covers the `Binding.Expr` position the corpus exercises only
    // THROUGH a Transform, and that 7.1 still decides the `rows` slot before 21.9 does.
    fun pipelineGrid(steps: String): String =
        "{\"id\":\"x\",\"kind\":{\"\$type\":\"DataGrid\",\"columns\":[],\"rowKeyField\":\"a\"," +
            "\"source\":{\"\$type\":\"Transform\",\"pipeline\":[$steps]," +
            "\"source\":{\"columns\":{\"a\":{\"validity\":[true],\"values\":[1]}}," +
            "\"schema\":[{\"name\":\"a\",\"type\":\"int\"}]}}}}"

    // A `coalesce` over n `col` leaves — n + 1 ColExpr nodes, the root counting as one.
    fun colExpr(n: Int): String =
        "{\"\$type\":\"coalesce\",\"exprs\":[" +
            (0 until n).joinToString(",") { "{\"\$type\":\"col\",\"name\":\"a\"}" } + "]}"

    // An `Expr` binding has no ROW, so its expression is built from `param` leaves rather than
    // `col` — with `col` the 3.3.2 column refusal answers first and the assertion measures
    // nothing. This is the shape `reject-limit-expr-nodes-transform-bypass` carries, which is the
    // point: it is exactly what a `Binding.Expr` refuses, and exactly what wrapping it in a
    // Transform used to smuggle past the bound.
    fun paramExpr(n: Int): String =
        "{\"\$type\":\"coalesce\",\"exprs\":[" +
            (0 until n).joinToString(",") { "{\"\$type\":\"param\",\"name\":\"p\"}" } + "]}"

    fun exprBoundText(expr: String): String =
        "{\"id\":\"x\",\"kind\":{\"\$type\":\"Markdown\",\"text\":{\"\$type\":\"Bound\"," +
            "\"binding\":{\"\$type\":\"Expr\",\"expr\":$expr," +
            "\"params\":[{\"from\":{\"\$type\":\"State\",\"key\":\"k\"},\"name\":\"p\"}]}}}}"

    fun skeletonRowsDoc(rows: String): String = "{\"id\":\"s\",\"kind\":{\"\$type\":\"Skeleton\",\"rows\":$rows}}"

    runner.check("limits/the-expression-budget-is-per-expression-not-per-pipeline") {
        // Twenty `derive` steps of ten nodes each are twenty cheap evaluations, not one
        // expensive one. Two steps each comfortably inside the bound must decode even though
        // their SUM is well past it — a whole-pipeline sum would refuse this legitimate shape
        // while catching no blow-up the per-expression bound misses.
        val step = "{\"\$type\":\"derive\",\"expr\":${colExpr(400)},\"name\":\"d\"}"
        decodeNode(pipelineGrid("$step,$step"))
    }
    runner.check("limits/an-oversized-pipeline-expression-is-refused-at-its-own-STEP") {
        val ok = "{\"\$type\":\"derive\",\"expr\":${colExpr(10)},\"name\":\"d\"}"
        val over = "{\"\$type\":\"filter\",\"pred\":${colExpr(WireLimits.MAX_EXPR_NODES)}}"
        val e =
            try {
                decodeNode(pipelineGrid("$ok,$over"))
                error("expected a pipeline expression one node past the bound to be refused")
            } catch (e: FuaranDecodeException) {
                e
            }
        if (e.code != FuaranDecodeException.LIMIT_EXCEEDED) error("expected LIMIT_EXCEEDED, got ${e.code}")
        // The offending STEP, not merely the binding — "one of your expressions is too big"
        // is not an actionable report in a pipeline of nine steps.
        if (e.path != "\$.kind.source.pipeline[1].pred") error("expected the offending step's path, got ${e.path}")
    }
    runner.check("limits/the-expression-bound-covers-a-Binding-Expr-too") {
        // The position 21.8 was written for, and the one the corpus reaches only THROUGH a
        // Transform: every `reject-limit-expr-nodes-*` vector is a pipeline, so a host that
        // bounded the pipeline alone would pass the corpus with the original position open.
        decodeNode(exprBoundText(paramExpr(WireLimits.MAX_EXPR_NODES - 1)))
        val e =
            try {
                decodeNode(exprBoundText(paramExpr(WireLimits.MAX_EXPR_NODES)))
                error("expected an Expr binding one node past the bound to be refused")
            } catch (e: FuaranDecodeException) {
                e
            }
        if (e.code != FuaranDecodeException.LIMIT_EXCEEDED) error("expected LIMIT_EXCEEDED, got ${e.code}")
        if (e.path != "\$.kind.text.binding.expr") error("expected the expression's own path, got ${e.path}")
    }
    runner.check("limits/skeleton-rows-at-the-bound-decodes-and-one-past-it-is-refused") {
        decodeNode(skeletonRowsDoc("${WireLimits.MAX_SKELETON_ROWS}"))
        val got = limitCodeOf(skeletonRowsDoc("${WireLimits.MAX_SKELETON_ROWS + 1}"))
        if (got != FuaranDecodeException.LIMIT_EXCEEDED) error("expected LIMIT_EXCEEDED, got $got")
    }
    runner.check("limits/7-1-decides-the-rows-slot-before-21-9-does") {
        // The ORDER is the whole of what keeps the two rules apart, and one misreading
        // breaches both at once: a host that read 21.9 as a narrowing of the slot's TYPE
        // answers WRONG_TYPE at the 32-bit maximum AND refuses the at-the-bound document the
        // check above requires. A value the slot cannot hold at all is a WRONG_TYPE...
        for (rows in listOf("2.5", "1e10", "3000000000", "\"NaN\"")) {
            val got = limitCodeOf(skeletonRowsDoc(rows))
            if (got != FuaranDecodeException.WRONG_TYPE) error("rows=$rows: expected WRONG_TYPE, got $got")
        }
        // ...and a 32-bit-VALID value past the bound is a limit breach, never a wrong type.
        // 10 001 cannot separate the two readings; the 32-bit maximum is the only value that
        // can, which is why the corpus's reject vector carries it.
        val got = limitCodeOf(skeletonRowsDoc("2147483647"))
        if (got != FuaranDecodeException.LIMIT_EXCEEDED) error("expected LIMIT_EXCEEDED, got $got")
    }
    runner.check("limits/the-skeleton-row-ceiling-is-an-UPPER-bound-only") {
        // A negative count expands nothing, so it is not a resource breach: answering
        // LIMIT_EXCEEDED would tell an author to come back under a ceiling when what they
        // wrote is a count that cannot be drawn at all. That is an authoring defect, and it
        // belongs to the pre-emit validator family this decode-only surface does not carry.
        decodeNode(skeletonRowsDoc("-1"))
    }

    // ----------------------------------------------------------------------- //
    // The URL safety floor
    // ----------------------------------------------------------------------- //
    //
    // Each of these is a real evasion rather than a synthetic permutation, and each is a case
    // an embedding app would otherwise have to rediscover for itself.
    for (ok in listOf("https://example.org/a?b=1#c", "http://example.org", "mailto:a@example.org", "tel:+441234567890")) {
        runner.check("url/allow-$ok") {
            if (FuaranUrlPolicy.sanitize(ok) != ok) error("$ok must pass the allowlist")
        }
    }
    for (ok in listOf("", "/settings", "#section", "?q=1")) {
        runner.check("url/allow-relative-'$ok'") {
            if (FuaranUrlPolicy.sanitize(ok) != ok) error("'$ok' is relative and must pass")
        }
    }
    for (bad in
        listOf(
            "javascript:alert(1)",
            "JAVASCRIPT:alert(1)",
            "java\tscript:alert(1)", // whitespace-split scheme — what a startsWith check misses
            "  javascript:alert(1)  ",
            "vbscript:x",
            "data:text/html,<script>x</script>",
            "file:///etc/passwd",
            "intent://evil#Intent;scheme=http;end",
            "//evil.example/x", // protocol-relative
            "\\\\evil.example\\x", // backslash form — normalises to '//' in several parsers
            "/\\evil.example",
            "myapp://open?id=1", // deny by default
        )
    ) {
        runner.check("url/refuse-$bad") {
            if (FuaranUrlPolicy.sanitize(bad) != null) error("$bad must be refused")
        }
    }
    runner.check("url/classify-names-the-scheme") {
        val r = FuaranUrlPolicy.classify("javascript:x")
        if (r !is SanitizedUrl.Rejected || !r.reason.contains("javascript")) {
            error("the refusal reason must name the scheme; got $r")
        }
    }
    runner.check("url/sanitized-href-on-a-literal-link") {
        val json =
            "{\"id\":\"l1\",\"kind\":{\"\$type\":\"Link\",\"href\":{\"\$type\":\"Static\"," +
                "\"value\":\"javascript:alert(1)\"},\"label\":\"Go\",\"download\":false}}"
        val link = decodeNode(json).kind as Link
        if (link.sanitizedHref !is SanitizedUrl.Rejected) error("a javascript: href must be rejected")
        // The raw value stays reachable — the floor is an accessor, not a decode-time filter,
        // so the projection remains a faithful view of the wire.
        if (link.href.literalString != "javascript:alert(1)") error("the raw href must survive decode")
    }
    runner.check("url/sanitized-href-is-dynamic-for-a-state-binding") {
        val json =
            "{\"id\":\"l2\",\"kind\":{\"\$type\":\"Link\",\"href\":{\"\$type\":\"State\",\"key\":\"dest\"}," +
                "\"label\":\"Go\",\"download\":false}}"
        val link = decodeNode(json).kind as Link
        if (link.sanitizedHref != SanitizedUrl.Dynamic) error("a State-bound href is not knowable at decode time")
        if (link.sanitizedHref.openable != null) error("a dynamic href must not be openable")
    }
    runner.check("url/sanitized-navigate-route") {
        if ((NavigateAction(LiteralText("/dashboard")) as Action).sanitizedNavigateRoute !=
            SanitizedUrl.Allowed("/dashboard")
        ) {
            error("a relative route must be allowed")
        }
        if ((NavigateAction(LiteralText("javascript:x")) as Action).sanitizedNavigateRoute !is SanitizedUrl.Rejected) {
            error("a javascript: route must be rejected")
        }
        if ((DispatchAction as Action).sanitizedNavigateRoute != null) error("only Navigate carries a route")
    }
    // Phase 1536 — a BOUND route is Dynamic, not rejected and not allowed. 3.6.21's obligation is
    // RESOLVE, THEN GATE: classifying the declaration would consult the floor about a template
    // nobody navigates to while the string the router actually receives went unexamined. This is
    // the same answer a bound `href` already gets, and the check sits beside that one so the pair
    // reads as one rule rather than two coincidences.
    runner.check("url/sanitized-navigate-route-bound-is-dynamic") {
        val bound = NavigateAction(BoundText(StateBinding("route")), NavigateTarget.Blank) as Action
        if (bound.sanitizedNavigateRoute != SanitizedUrl.Dynamic) {
            error("a bound route is not knowable at decode time")
        }
        if (bound.sanitizedNavigateRoute?.openable != null) error("a dynamic route must not be openable")
    }

    // ----------------------------------------------------------------------- //
    // Phase 1111 — the `embed` egress class (WIRE_FORMAT 19.1)
    // ----------------------------------------------------------------------- //
    //
    // A slot that EXECUTES does not ride the ordinary §19 accept set, so `Embed.sanitizedSrc` is a
    // separate accessor rather than a third caller of `Binding.sanitizedUrl`. These checks pin the
    // two departures that make it a different class rather than a narrower spelling of the same
    // one — and both are things §19 ACCEPTS, which is why neither can be left to the shared floor's
    // own corpus cases.
    fun embed(src: String): Embed = Embed(src = StaticBinding(JsonString(src)), title = LiteralText("t"))

    runner.check("embed-egress/https-is-the-whole-accept-set") {
        if (embed("https://player.example/x").sanitizedSrc != SanitizedUrl.Allowed("https://player.example/x")) {
            error("an https embed source must be allowed")
        }
    }
    runner.check("embed-egress/http-is-refused-where-the-ordinary-floor-accepts-it") {
        // The sharper of the two departures to get wrong, because §19 accepts `http` for every
        // other slot: a document delivered over a channel any intermediary can rewrite is an
        // intermediary's SCRIPT running in a frame this page created, which is a risk that does
        // not arise when the same channel delivers an image.
        if (FuaranUrlPolicy.sanitize("http://player.example/x") == null) {
            error("the probe is vacuous — the ordinary floor already refuses http, so refusing it here proves nothing")
        }
        if (embed("http://player.example/x").sanitizedSrc !is SanitizedUrl.Rejected) {
            error("an http embed source must be refused by the embed class")
        }
    }
    runner.check("embed-egress/a-schemeless-reference-is-refused") {
        // The subtler departure: a relative reference names a SAME-ORIGIN document, and a
        // same-origin frame is exactly the shape where a document granted both AllowSameOrigin and
        // AllowScripts can reach its own frame element and remove the sandbox from it. A host that
        // wants to compose its own content has `Mount`; this kind is for the uncooperative third
        // party. The ordinary floor accepts a relative path, so again the probe is verified first.
        if (FuaranUrlPolicy.sanitize("/embed/harbour") == null) {
            error("the probe is vacuous — the ordinary floor already refuses a relative path")
        }
        for (relative in listOf("/embed/harbour", "embed/harbour", "?q=1", "#frag", "")) {
            if (embed(relative).sanitizedSrc !is SanitizedUrl.Rejected) {
                error("the schemeless reference '$relative' must be refused by the embed class")
            }
        }
    }
    runner.check("embed-egress/normalisation-is-shared-with-rule-1") {
        // 19.1 rule 1 is §19's, unchanged, and sharing it is deliberate: it is what makes any
        // positional or prefix test see the string a parser will see. An interior tab and leading
        // C0 space must not smuggle a scheme past the single-scheme accept set.
        if (embed("  https://player.example/x  ").sanitizedSrc != SanitizedUrl.Allowed("https://player.example/x")) {
            error("leading and trailing C0-or-space must be stripped before the scheme test")
        }
        if (embed("java\tscript:alert(1)").sanitizedSrc !is SanitizedUrl.Rejected) {
            error("the classic tab evasion must not reach the accept set")
        }
    }
    runner.check("embed-egress/a-dynamic-source-is-not-knowable-here") {
        // The same three-case posture every other accessor takes: "refused" and "not knowable yet"
        // are different facts and call for different handling.
        val dynamic = Embed(src = StateBinding("url", null), title = LiteralText("t"))
        if (dynamic.sanitizedSrc != SanitizedUrl.Dynamic) error("a State-bound embed source is not knowable at decode time")
        if (dynamic.sanitizedSrc.openable != null) error("a dynamic source must not be openable")
    }
    runner.check("embed-egress/the-wire-document-is-still-VALID") {
        // 19.1's closing sentence, and the half a host most easily gets wrong by being helpful:
        // this is a RENDER-time obligation, not a wire constraint. A document naming an http or
        // relative embed source decodes cleanly; the accessor is where the refusal lives.
        decodeNode(
            "{\"id\":\"e\",\"kind\":{\"\$type\":\"Embed\",\"src\":{\"\$type\":\"Static\",\"value\":\"http://x.example/y\"}," +
                "\"title\":\"t\"}}",
        )
    }

    // ----------------------------------------------------------------------- //
    // The SANITIZATION family (WIRE_FORMAT 19 + 22) - semantic invariants
    // ----------------------------------------------------------------------- //
    //
    // Unlike every other family here this one is NOT byte-parity: the markup a host emits
    // around a URL differs legitimately between an F# React renderer, a Go static-HTML
    // emitter and this native projection, so comparing bytes would pin accidents. The family
    // states invariants instead, and each case carries the URL parser's own verdict
    // (`off-origin` / `same-origin` / `scheme-refused`) so a "must reject this" claim is
    // backed by what a real parser does rather than by a reading of the specification.
    //
    // ONE group applies to this surface, and the reasons the others do not are recorded
    // rather than left to inference:
    //
    //   * `url-floor` (19) - APPLICABLE and asserted. `Link.href`, `Image.src` and
    //     `Navigate.route` all reach the embedding app, which may hand them to an Intent or
    //     a browser, so the scheme floor is this surface's real exposure.
    //   * `markdown-body`, `text-source` (22) - NOT APPLICABLE. There is no markup emission
    //     and no HTML-parsing text path anywhere in this projection: text reaches a Compose
    //     Text node as CONTENT, so there is no markup for a payload to break out of. That is
    //     a structural property of rendering into native views, not a gap.
    //   * `extra-attributes` (22) - NOT APPLICABLE. The ExtraAttributes seam does not exist
    //     on a decoded tree here, and every attribute this renderer sets is
    //     renderer-controlled. (The same declaration `fuaran-go` makes, for the same reason.)
    //
    // The CLAIMED-GROUPS GUARD below is the load-bearing part. Without it a group added to
    // the corpus later would read as covered while being silently untested - the exact shape
    // 22.2 refuses - so a group this leg neither runs nor names as not-applicable FAILS.
    val notApplicableGroups =
        mapOf(
            "markdown-body" to "no markup emission and no HTML-parsing text path - text renders as content",
            "text-source" to "no markup emission and no HTML-parsing text path - text renders as content",
            "extra-attributes" to "the ExtraAttributes seam does not exist on a decoded tree here",
            "theme-css" to "no CSS stylesheet or <style> emission - theme tokens map to native palette objects",
            "css-value" to "no CSS declaration emission - layout properties map to typed native modifiers",
            "paint-value" to "no CSS paint-grammar emission - colours resolve into typed native colour values",
        )

    val sanitizationManifest = File(File(corpus, "sanitization"), "manifest.json")
    if (!sanitizationManifest.isFile) {
        println("FAIL: sanitization/manifest.json absent - the render-time floor family did not run")
        kotlin.system.exitProcess(1)
    }
    val sanRoot = Json.parse(sanitizationManifest.readText()) as JsonObject
    val sanGroups = (sanRoot["groups"] as JsonArray).items.map { it as JsonObject }
    var urlFloorCases = 0
    for (g in sanGroups) {
        val gid = (g["id"] as JsonString).value
        if (gid == "url-floor") {
            val cases = (g["cases"] as JsonArray).items.map { it as JsonObject }
            urlFloorCases = cases.size
            for (c in cases) {
                val id = (c["id"] as JsonString).value
                val input = (c["input"] as JsonString).value
                val invariant = (c["invariant"] as JsonString).value
                val expected = (c["expected"] as? JsonString)?.value
                runner.check("sanitization/url-floor/$id") {
                    val got = FuaranUrlPolicy.sanitize(input)
                    when (invariant) {
                        "reject" ->
                            if (got != null) {
                                error("the floor ACCEPTED '$input' as '$got' (reason: ${(c["reason"] as? JsonString)?.value})")
                            }
                        "accept" -> {
                            if (got == null) error("the floor REJECTED '$input', which resolves same-origin")
                            // The emitted form is the 19 rule-1 normalised one, which is NOT
                            // always the input: an accepted URL carrying an interior tab loses
                            // it, because that is what a parser would have read anyway.
                            if (expected != null && got != expected) {
                                error("expected the normalised form '$expected', got '$got'")
                            }
                        }
                        else -> error("unknown invariant '$invariant'")
                    }
                }
            }
            continue
        }
        val reason = notApplicableGroups[gid]
        if (reason == null) {
            println(
                "FAIL: sanitization group '$gid' is neither run nor declared not-applicable - " +
                    "it would read as covered while being untested",
            )
            kotlin.system.exitProcess(1)
        }
        // Logged, not silent: a reader sees WHY the group did not execute rather than
        // inferring it from an absence.
        println("sanitization/$gid: NOT APPLICABLE - $reason")
    }
    if (urlFloorCases == 0) {
        println("FAIL: the sanitization url-floor group enumerated ZERO cases")
        kotlin.system.exitProcess(1)
    }
    println("sanitization/url-floor: $urlFloorCases cases asserted against the URL floor")

    // ----------------------------------------------------------------------- //
    // The ACCESSIBILITY-TRAIT leg (WIRE_FORMAT 3.1)
    // ----------------------------------------------------------------------- //
    //
    // The node-round-trip family above proves each fixture DECODES; it says nothing
    // about what landed in the trait's six slots, because this surface has no
    // canonical encoder to compare bytes against. So the accessibility family gets
    // its own value assertions: the slot each fixture populated, the binding form it
    // carried, and — the two that a fold bug and a loose reader each got wrong once
    // — a custom role's CASE and a `liveRegion` token's membership of the closed set.
    //
    // This is the DECODE half of the trait's certification. The PROJECTION half — the
    // mapping onto semantics properties, and the drop set — runs beside it in the same
    // gate, over the same fixtures, in `AccessibilityCorpusHarness`: the projection's
    // result type is platform-neutral, so it no longer needs a machine carrying the
    // Android SDK. Only the reachability of the emitted Compose semantics does, and that
    // is all `AccessibilityProjectionTest` keeps.
    val a11yFixtures =
        listOf(
            "a11y-wrapper-all-slots",
            "a11y-wrapper-state-bound",
            "a11y-alert-assertive",
            "a11y-link-labelled",
            "a11y-button-named",
            "a11y-image-decorative",
        )
    var a11yChecked = 0
    for (id in a11yFixtures) {
        val file = File(corpus, "nodes/$id.json")
        if (!file.isFile) continue
        a11yChecked++
        runner.check("accessibility/$id") {
            val a = decodeNode(file.readText()).accessibility ?: error("the trait decoded to nothing")
            when (id) {
                "a11y-wrapper-all-slots" -> {
                    if (staticString(a.label) != "Channel performance summary") error("label: ${a.label}")
                    if (a.labelledBy != "a11y-wrapper-heading") error("labelledBy: ${a.labelledBy}")
                    if (a.describedBy != "a11y-wrapper-note") error("describedBy: ${a.describedBy}")
                    if (a.role != "region") error("role: ${a.role}")
                    if (a.liveRegion != "polite") error("liveRegion: ${a.liveRegion}")
                    // An explicit Static FALSE — distinct on the wire from omitted.
                    if (staticBool(a.hidden) != false) error("hidden: ${a.hidden}")
                }
                "a11y-wrapper-state-bound" -> {
                    // The State form carries its own declared default; the surface
                    // keeps the binding rather than resolving it here.
                    val label = a.label as? StateBinding ?: error("label is not State-bound: ${a.label}")
                    if (label.key != "footerLabel") error("label key: ${label.key}")
                    if ((label.defaultValue as? JsonString)?.value != "Site footer") {
                        error("label default: ${label.defaultValue}")
                    }
                    // The CASE survives decode — the exact spelling a fold bug rewrote.
                    if (a.role != "doc-pageFooter") error("the custom role's case was folded: ${a.role}")
                    if (a.liveRegion != "off") error("liveRegion: ${a.liveRegion}")
                    if (a.hidden !is StateBinding) error("hidden is not State-bound: ${a.hidden}")
                }
                "a11y-alert-assertive" -> {
                    if (a.role != "alert") error("role: ${a.role}")
                    if (a.liveRegion != "assertive") error("liveRegion: ${a.liveRegion}")
                    if (a.label != null) error("no label slot was authored: ${a.label}")
                }
                "a11y-link-labelled" -> {
                    if (staticString(a.label) != "Read the 2026 annual report (PDF)") error("label: ${a.label}")
                    if (a.role != null) error("no role slot was authored: ${a.role}")
                }
                "a11y-button-named" -> {
                    if (staticString(a.label) != "Refresh revenue figures") error("label: ${a.label}")
                    if (a.role != "button") error("role: ${a.role}")
                }
                "a11y-image-decorative" -> {
                    // The slot whose absence went unnoticed on two hosts for weeks.
                    if (staticBool(a.hidden) != true) error("hidden: ${a.hidden}")
                    if (a.label != null) error("no label slot was authored: ${a.label}")
                }
            }
        }
    }
    if (a11yChecked != a11yFixtures.size) {
        println(
            "FAIL: the accessibility family enumerated $a11yChecked of ${a11yFixtures.size} fixtures - " +
                "a leg that quietly checked a subset reads as covered while being untested",
        )
        kotlin.system.exitProcess(1)
    }
    println("accessibility: $a11yChecked trait-bearing fixtures asserted slot by slot")

    // ----------------------------------------------------------------------- //
    // The TREND-POLARITY leg (WIRE_FORMAT 3.6.1)
    // ----------------------------------------------------------------------- //
    //
    // `nodes/metric-inverted-polarity.json` proves the POSITIVE case through the
    // node-round-trip family above — but only that it DECODES, since this surface has
    // no canonical encoder to compare bytes against. So the slot gets its own value
    // assertion, plus the three things a fixture structurally cannot prove: the
    // DEFAULT when the key is absent (a fixture can only pin a document that exists),
    // the REFUSAL of the spelling the specification reserved (a corpus reject fixture
    // for it would assert the reservation is closed, which is the claim it withholds),
    // and that an INERT declaration survives.
    //
    // The RENDER half of the same rule — sentiment = sign x polarity, the glyph and the
    // spoken label — runs beside it in the same gate, in `TrendSentimentHarness`.
    run {
        val fixture = File(corpus, "nodes/metric-inverted-polarity.json")
        if (fixture.isFile) {
            runner.check("trendPolarity/metric-inverted-polarity") {
                val n = decodeNode(fixture.readText())
                val k = n.kind as? Metric ?: error("not a Metric")
                if (k.trendPolarity != TrendPolarity.LowerIsBetter) error("polarity: ${k.trendPolarity}")
                if (k.trend == null) error("the fixture's trend slot decoded to nothing")
                // The pair one `tone` slot could never express, and the whole argument for the
                // field: the tile says the reading stands badly, the polarity says the quantity is
                // improving. Nothing derives either from the other.
                if (n.style?.tone != ToneVariant.Warning) error("tone was rewritten by the polarity: ${n.style?.tone}")
            }
        }
        val base =
            "{\"id\":\"m\",\"kind\":{\"\$type\":\"Metric\",\"label\":\"Revenue\"," +
                "\"value\":{\"\$type\":\"Static\",\"value\":42.0}"

        runner.check("trendPolarity/absentIsHigherIsBetter") {
            // A DEFAULT, not a third state — which is why the model slot is total rather than
            // nullable, and why this asserts a value rather than an absence.
            val k = decodeNode("$base}}").kind as? Metric ?: error("not a Metric")
            if (k.trendPolarity != TrendPolarity.HigherIsBetter) error("polarity: ${k.trendPolarity}")
        }

        runner.check("trendPolarity/inertDeclarationSurvives") {
            // Clause 4: a polarity with no `trend` is legal and says nothing. It is KEPT rather
            // than dropped — dropping it would silently rewrite the author's document because this
            // surface judged the declaration pointless.
            val k = decodeNode("$base,\"trendPolarity\":\"LowerIsBetter\"}}").kind as? Metric ?: error("not a Metric")
            if (k.trendPolarity != TrendPolarity.LowerIsBetter) error("polarity: ${k.trendPolarity}")
            if (k.trend != null) error("a trend appeared from nowhere: ${k.trend}")
        }

        runner.check("trendPolarity/reservedNeutralRefusedByDefaultDeny") {
            // The whole point of modelling the reserved case as ABSENCE FROM THE CASE SET rather
            // than as a case the decoder refuses: default-deny does the work, and the expected-list
            // diagnostic cannot advertise a spelling the format does not accept.
            val e =
                runCatching { decodeNode("$base,\"trendPolarity\":\"Neutral\"}}") }.exceptionOrNull()
                    as? FuaranDecodeException ?: error("'Neutral' was ACCEPTED, or threw the wrong type")
            if (e.code != FuaranDecodeException.UNKNOWN_DU_CASE) error("code: ${e.code}")
            if (e.path != "$.kind.trendPolarity") error("path: ${e.path}")
            val msg = e.message ?: error("no message")
            if (!msg.contains("HigherIsBetter, LowerIsBetter")) error("expected-list drifted: $msg")
            // Scoped to the expected-list HALF deliberately: the message also echoes the rejected
            // spelling as the got-value, so a bare contains("Neutral") reads red on a CORRECT
            // refusal. The sibling Swift surface's first run of this assertion did exactly that.
            val expectedList = msg.substringAfter("expected one of ", "")
            if (expectedList.isEmpty()) error("no expected-list in: $msg")
            if (expectedList.contains("Neutral")) error("the reserved case leaked into the expected list")
        }

        runner.check("trendPolarity/noAliasArmIsRegistered") {
            // Neither the boolean spelling 3.6.1 refuses nor a direction word is aliased. Accepting
            // either would silently decide a question the wire deliberately left to a declaration.
            for (spelling in listOf("Inverted", "Descending", "lowerIsBetter")) {
                val threw = runCatching { decodeNode("$base,\"trendPolarity\":\"$spelling\"}}") }.isFailure
                if (!threw) error("'$spelling' must not be accepted")
            }
        }
    }

    // ----------------------------------------------------------------------- //
    // The OVERLAY-ANCHOR leg (WIRE_FORMAT 3.6.11)
    // ----------------------------------------------------------------------- //
    //
    // `Modal.anchor` was the last named slot in the vocabulary this surface decoded and
    // then DROPPED, and the drop was structurally invisible: the node-round-trip family
    // proves `popover-anchored-1` and `popover-open-1` decode, this surface has no
    // canonical encoder to compare bytes against, and a discarded member fails nothing.
    // It surfaced only as a host unable to say which node its popover belonged to. So the
    // slot gets its own value assertions, plus the two a stored fixture cannot pin:
    // ABSENCE on a blocking modal (null, not an invented target) and the REFUSAL of a
    // non-string.
    //
    // Nothing here asserts PLACEMENT, and that is 3.6.11's own division rather than a gap
    // in this leg: the wire names no pixel, no offset and no flip strategy, so what a
    // decoder owes is that the declaration survives — where the surface is put is the
    // renderer's, and the Compose floor renders it in flow at the node's own document
    // position (rule 7).
    run {
        for ((name, expected) in
            listOf("nodes/popover-anchored-1.json" to "swatch", "nodes/popover-open-1.json" to "help-trigger")) {
            val fixture = File(corpus, name)
            if (fixture.isFile) {
                runner.check("overlayAnchor/${name.substringAfterLast('/').removeSuffix(".json")}") {
                    val k = decodeNode(fixture.readText()).kind as? Modal ?: error("not a Modal")
                    if (k.modality != ModalityKind.Popover) error("modality: ${k.modality}")
                    if (k.anchor != expected) error("anchor: ${k.anchor}")
                }
            }
        }

        val blocking =
            "{\"id\":\"m\",\"kind\":{\"\$type\":\"Modal\",\"children\":[],\"dismissable\":true," +
                "\"open\":{\"\$type\":\"Static\",\"value\":false}"

        runner.check("overlayAnchor/absentOnABlockingModalIsNull") {
            // A blocking modal belongs to no node, and an anchorless popover is a legal document
            // too. Neither gets a target invented for it.
            val k = decodeNode("$blocking}}").kind as? Modal ?: error("not a Modal")
            if (k.anchor != null) error("an anchor appeared from nowhere: ${k.anchor}")
            if (k.modality != ModalityKind.Modal) error("modality: ${k.modality}")
        }

        runner.check("overlayAnchor/carriedOnABlockingModalRatherThanDropped") {
            // 3.6.11 calls `anchor` meaningful for `Popover` ONLY — which is a statement about
            // MEANING, not a decode rule. Dropping it here because this decoder judged it
            // pointless would silently rewrite the author's document, the same argument the
            // inert-trendPolarity clause makes one leg above.
            val k = decodeNode("$blocking,\"anchor\":\"swatch\"}}").kind as? Modal ?: error("not a Modal")
            if (k.anchor != "swatch") error("anchor: ${k.anchor}")
        }

        runner.check("overlayAnchor/aNonStringAnchorIsWrongType") {
            val e =
                runCatching { decodeNode("$blocking,\"anchor\":7}}") }.exceptionOrNull()
                    as? FuaranDecodeException ?: error("a numeric anchor was ACCEPTED, or threw the wrong type")
            if (e.code != FuaranDecodeException.WRONG_TYPE) error("code: ${e.code}")
            if (e.path != "$.kind.anchor") error("path: ${e.path}")
        }
    }

    // ----------------------------------------------------------------------- //
    // The MEDIA-VOCABULARY leg (WIRE_FORMAT 3.6.2 - 3.6.6)
    // ----------------------------------------------------------------------- //
    //
    // The families above prove each media fixture DECODES and each media reject vector is
    // REFUSED with the canonical code and path. They cannot prove what landed in the slots,
    // because this surface has no canonical encoder to compare bytes against — and three of
    // this change-set's rules are about ABSENCE, which no stored fixture can pin at all:
    //
    //   * absent `srcSet` MEANS the empty list (the missing-list-field class). A decoder
    //     answering null/None here has produced a value its own encoder cannot round-trip,
    //     and it is the single most likely cross-host divergence in the slot.
    //   * absent `fit`/`aspectRatio`/`loading` restore the identity defaults, so a document
    //     written before they existed decodes to today's behaviour.
    //   * absent `controls` means TRUE — the inverted polarity — while absent `loop` and
    //     absent `expandable` mean false. One reader getting the inversion backwards silently
    //     takes the transport away from every keyboard user.
    //
    // And one rule is about a slot that does not exist: `Audio` carries NO autoplay pathway.
    // That is stronger than a default of false, so it is asserted as unrepresentability —
    // an `autoplay` beside an `Audio` discriminator has nowhere to land and is tolerated as
    // the unknown key it is, never absorbed into a flag.
    run {
        fun imageFixture(id: String): Image? =
            File(corpus, "nodes/$id.json").takeIf { it.isFile }?.let { decodeNode(it.readText()).kind as? Image }

        fun mediaOf(kindJson: String): Media =
            decodeNode("{\"id\":\"m\",\"kind\":{\"\$type\":\"Media\",\"label\":\"Commentary\"," +
                "\"src\":{\"\$type\":\"Static\",\"value\":\"/a.mp3\"},\"kind\":$kindJson}}").kind as Media

        runner.check("media/image-presentation-tokens-decode") {
            val k = imageFixture("image-presentation-1") ?: error("fixture absent")
            if (k.fit != ImageFit.Cover) error("fit: ${k.fit}")
            if (k.aspectRatio != ImageAspect.SixteenNine) error("aspectRatio: ${k.aspectRatio}")
            if (k.loading != ImageLoading.Lazy) error("loading: ${k.loading}")
        }
        runner.check("media/image-presentation-absent-restores-the-identity") {
            // The claim `nodes/image-1.json` is the PROOF of rather than a restatement of: the
            // pre-phase document decodes to today's behaviour on all three axes.
            val k = imageFixture("image-1") ?: error("fixture absent")
            if (k.fit != ImageFit.Natural) error("fit: ${k.fit}")
            if (k.aspectRatio != ImageAspect.Natural) error("aspectRatio: ${k.aspectRatio}")
            if (k.loading != ImageLoading.Eager) error("loading: ${k.loading}")
            if (k.caption != null) error("a caption appeared from nowhere: ${k.caption}")
            if (k.expandable) error("expandable must default to false")
        }
        runner.check("media/image-srcset-absent-is-the-EMPTY-LIST-not-null") {
            val k = imageFixture("image-1") ?: error("fixture absent")
            if (k.srcSet != emptyList<SrcSetEntry>()) error("absent srcSet must decode to the empty list; got ${k.srcSet}")
        }
        runner.check("media/image-srcset-preserves-the-AUTHORED-order") {
            // The fixture is authored DESCENDING by width precisely so a re-sorting host fails it.
            // Presentation order (ascending) is a renderer's business; the wire is ordered data.
            val k = imageFixture("image-srcset-1") ?: error("fixture absent")
            val widths = k.srcSet.map { it.width }
            if (widths != listOf(1600, 800, 400)) error("authored order was not preserved: $widths")
            if (staticString(k.srcSet[0].src) != "/harbour-1600.jpg") error("entry 0 src: ${k.srcSet[0].src}")
        }
        runner.check("media/image-caption-is-a-full-TextSource") {
            // The rule a second host is most likely to break, because a caption reads like a
            // string: every case of the DU rides the slot, arg bag included.
            val literal = imageFixture("image-caption-1") ?: error("fixture absent")
            if (literal.caption != LiteralText("The harbour at dawn, 1908. Oil on canvas.")) {
                error("literal caption: ${literal.caption}")
            }
            val i18n = imageFixture("image-caption-i18n-1") ?: error("fixture absent")
            val c = i18n.caption as? I18nText ?: error("an I18n caption narrowed to a string: ${i18n.caption}")
            if (c.key != "gallery.caption.harbour") error("i18n key: ${c.key}")
            if (c.args == null) error("the arg bag was dropped")
        }
        runner.check("media/image-expandable-composes-with-the-other-five-slots") {
            val k = imageFixture("image-expandable-figure-1") ?: error("fixture absent")
            if (!k.expandable) error("expandable was not read")
            if (k.aspectRatio != ImageAspect.FourThree || k.fit != ImageFit.Cover) error("presentation slots: $k")
            if (k.caption == null) error("caption was dropped")
            if (k.srcSet.map { it.width } != listOf(400, 800)) error("srcSet: ${k.srcSet}")
        }
        runner.check("media/media-shared-bool-defaults-including-the-INVERTED-one") {
            val k = decodeNode(File(corpus, "nodes/media-video-1.json").readText()).kind as Media
            // `controls` is omitted at TRUE — the second such slot in the vocabulary. A reader that
            // took the ordinary polarity here removes the transport from every keyboard user, and
            // the document that says so is the one that omits the key.
            if (!k.controls) error("absent controls must mean TRUE")
            if (k.loop) error("absent loop must mean false")
            if (k.kind != Video()) error("the minimum Video payload is the bare discriminator; got ${k.kind}")
        }
        runner.check("media/media-video-autoplay-and-poster-live-in-the-CASE") {
            val autoplay = decodeNode(File(corpus, "nodes/media-video-autoplay-1.json").readText()).kind as Media
            val v = autoplay.kind as? Video ?: error("not a Video: ${autoplay.kind}")
            if (!v.autoplay) error("autoplay was not read")
            if (autoplay.controls) error("an explicit controls:false was not read")
            if (!autoplay.loop) error("loop was not read")
            val poster = decodeNode(File(corpus, "nodes/media-video-poster-1.json").readText()).kind as Media
            val pv = poster.kind as? Video ?: error("not a Video")
            if (staticString(pv.poster) != "/walkthrough-poster.jpg") error("poster: ${pv.poster}")
        }
        runner.check("media/AUDIO-HAS-NO-AUTOPLAY-PATHWAY") {
            // The load-bearing assertion of the whole section, and the reason the variant is a sum
            // rather than a flag beside a `mediaType` string. `Audio` declares no slot, so an
            // `autoplay` beside it is an ordinary unknown key: tolerated by rule 2, landing
            // nowhere. A host modelling this as `Media(autoplay: Bool, kind: String)` would decode
            // the same document into a page that begins making sound unbidden.
            val plain = mediaOf("{\"\$type\":\"Audio\"}")
            if (plain.kind != Audio) error("kind: ${plain.kind}")
            val withAutoplay = mediaOf("{\"\$type\":\"Audio\",\"autoplay\":true}")
            if (withAutoplay.kind != Audio) error("an autoplay declaration reached the Audio case: ${withAutoplay.kind}")
            // Stated at the type level too, so the claim is not merely about these two documents:
            // there is no member to read, on any Audio value this decoder can produce.
            if (Audio::class.java.declaredFields.any { it.name.contains("autoplay", ignoreCase = true) }) {
                error("the Audio case grew an autoplay slot — 3.6.6's strongest rule is no longer structural")
            }
        }
        runner.check("media/mediaKind-is-\$type-discriminated-so-the-refusal-carries-it") {
            // 6: the discriminated position reports at `.\$type`, not at the bare slot — which is
            // what distinguishes this refusal from `aspectRatio`'s one line above it.
            val e =
                runCatching { mediaOf("{\"\$type\":\"Stream\"}") }.exceptionOrNull() as? FuaranDecodeException
                    ?: error("'Stream' was ACCEPTED, or threw the wrong type")
            if (e.code != FuaranDecodeException.UNKNOWN_DU_CASE) error("code: ${e.code}")
            if (e.path != "\$.kind.kind.\$type") error("path: ${e.path}")
        }
    }

    // ----------------------------------------------------------------------- //
    // The BARE STATE TRANSFORM SOURCE leg (WIRE_FORMAT 16)
    // ----------------------------------------------------------------------- //
    //
    // `{"$type":"State","key":k}` in a Transform's `source` slot carries no payload member.
    // `unwrapTransformSource` refused it: there was nothing to unwrap to, so the transform
    // "had no data". That was correct while nothing else could fill the slot; under 24.4 a
    // SIBLING reader's declaration fills it, so the refusal was rejecting the most direct
    // spelling of "I read this key and carry no data of my own" - the one FUARAN106's remedy
    // text tells an author to write.
    //
    // No stored fixture pins the bare spelling: the corpus is a shared gate and keeps the
    // `"defaultValue": []` spelling deliberately, so respelling it there would redden a host
    // that has not adopted this. The assertion therefore rides here, like the three
    // absence rules in the media leg above and for the same reason.
    run {
        fun badge(source: String): Node =
            decodeNode(
                "{\"id\":\"member-count\",\"kind\":{\"\$type\":\"Badge\",\"label\":" +
                    "{\"\$type\":\"Bound\",\"binding\":{\"\$type\":\"Transform\",\"pipeline\":[" +
                    "{\"\$type\":\"groupBy\",\"aggs\":[{\"fn\":\"count\",\"name\":\"n\",\"of\":\"team\"}],\"keys\":[]}]," +
                    "\"source\":$source}},\"variant\":\"Info\"}}",
            )

        fun transformSource(n: Node): JsonValue {
            val label = (n.kind as? Badge)?.label ?: error("not a Badge: ${n.kind}")
            val binding = (label as? BoundText)?.binding ?: error("label is not a bound binding: $label")
            return (binding as? TransformBinding)?.source ?: error("not a Transform: $binding")
        }

        runner.check("state-source/the-BARE-State-wrapper-is-a-live-source-not-a-refusal") {
            // Held RAW and returned UNCHANGED — this surface validates the envelope rather than
            // rewriting it — so the assertion is that the bare wrapper survives verbatim, which
            // is also what would let a canonical re-encode round-trip if this tier ever gained one.
            val src = transformSource(badge("{\"\$type\":\"State\",\"key\":\"members\"}"))
            val o = src as? JsonObject ?: error("the source was rewritten to ${src::class.simpleName}")
            if ((o["\$type"] as? JsonString)?.value != "State") error("the envelope was not preserved: $o")
            if ((o["key"] as? JsonString)?.value != "members") error("the live slot's key was lost: $o")
            if (o["defaultValue"] != null) error("a defaultValue appeared from nowhere: $o")
        }
        runner.check("state-source/the-two-data-less-spellings-are-ONE-dialect") {
            // The empty-array spelling said the same thing while the bare one was refused. Both
            // must now reach the slot, and neither may be normalised into the other — each stays
            // the bytes it arrived as.
            val empty = transformSource(badge("{\"\$type\":\"State\",\"defaultValue\":[],\"key\":\"members\"}"))
            val o = empty as? JsonObject ?: error("the source was rewritten to ${empty::class.simpleName}")
            if (o["defaultValue"] !is JsonArray) error("the empty array was normalised away: $o")
        }
        runner.check("state-source/the-widening-is-SCOPED-to-the-State-envelope") {
            // The go-red half. A check that only ever passes cannot tell a decoder that ACCEPTS
            // the bare State wrapper from one that stopped validating envelopes at all. `Static`
            // and `Bound` name no live slot, so nothing can seed them and an empty one genuinely
            // has no data — both must still refuse, at their own path.
            for (source in listOf("{\"\$type\":\"Static\"}", "{\"\$type\":\"Bound\"}")) {
                val e =
                    runCatching { badge(source) }.exceptionOrNull() as? FuaranDecodeException
                        ?: error("$source was ACCEPTED — the widening is not scoped to the State wrapper")
                if (e.code != FuaranDecodeException.WRONG_TYPE) error("$source code: ${e.code}")
                if (!e.path.startsWith("\$")) error("$source path is not \$-rooted: ${e.path}")
            }
        }
    }


    // ----------------------------------------------------------------------- //
    // Phase 1128 — refusal by CLASS, proven with corrected twins
    // ----------------------------------------------------------------------- //
    //
    // The reject leg above pins the code and the path, and that is already stronger than most
    // hosts manage. It is still not enough on its own for a wave that ADDS KINDS, and the reason
    // is specific: before this change every Embed, Tree and Combobox document was refused —
    // `WRONG_NODE_KIND` / `UNKNOWN_DU_CASE` at the discriminator — so a surface could grow a
    // discriminator arm, decode nothing inside it, and watch a whole family of reject vectors go
    // green off the back of a refusal that has nothing to do with the value the vector is about.
    // That accident is recorded on an earlier phase of this repo; it is not hypothetical.
    //
    // So each malformed document is paired with a CORRECTED TWIN that differs from it in the
    // offending VALUE and in nothing else — the substitution is written out, one per pair, so a
    // reader can see it is a repair rather than a different document. A twin that decodes proves
    // the refusal was about that value; a twin that does not proves the checker is measuring
    // something incidental, which is the failure this pairing exists to make visible.
    fun corpusText(relative: String): String = File(corpus, relative).readText()

    //
    // [repairs] is a LIST because one vector needs two, and that turned out to be a finding rather
    // than an inconvenience: `reject-combobox-allowfreetext-nonbool` also carries
    // `"onSubmit":"<closure>"`, a bare sentinel string in an `Action` slot that the reference host
    // refuses too (WRONG_TYPE, with a didactic message). The vector is unaffected — field order
    // means the `allowFreeText` refusal comes first, which is what it pins — but a twin repairing
    // only that value is refused for the SECOND reason and proves nothing about the first. Every
    // repair is written out here for exactly that reason: a twin whose substitutions are hidden
    // is a probe nobody can audit.
    fun twin(name: String, relative: String, vararg repairs: Pair<String, String>) =
        runner.check("refusal-by-class/$name") {
            val malformed = corpusText(relative)
            for ((from, _) in repairs) {
                if (!malformed.contains(from)) {
                    error("the substitution target is not in $relative — this twin repairs nothing")
                }
            }
            // The malformed original must still be REFUSED. Without this leg a decoder that
            // stopped refusing altogether would pass the twin half and say nothing.
            runCatching { decodeNode(malformed) }.exceptionOrNull() as? FuaranDecodeException
                ?: error("$relative was ACCEPTED — the vector's own refusal is gone")
            val repaired = repairs.fold(malformed) { acc, (from, to) -> acc.replace(from, to) }
            if (repaired == malformed) error("the substitution changed nothing")
            // …and the twin must DECODE. If it does not, the refusal above was about something
            // other than the value under test.
            decodeNode(repaired)
        }

    // 3.6.6 text tracks (1110). Both vectors sit one level INSIDE an array element, which is the
    // position a host walking array elements more loosely than its records gets wrong.
    twin(
        "media-track-missing-srclang",
        "reject/reject-media-track-missing-srclang.json",
        "\"label\":\"English captions\"" to "\"label\":\"English captions\",\"srcLang\":\"en\"",
    )
    twin(
        "media-track-default-nonbool",
        "reject/reject-media-track-default-nonbool.json",
        "\"default\":\"true\"" to "\"default\":true",
    )
    // 3.6.8 Embed (1111). The permission pair is the sharpest of the set: both refusals report at
    // the ELEMENT's own path with no `${'$'}type`, so a host that had merely grown a node-kind arm and
    // left the list untyped fails them at the PATH even where the code happens to agree.
    twin(
        "embed-missing-title",
        "reject/reject-embed-missing-title.json",
        "\"kind\":{\"\$type\":\"Embed\"," to "\"kind\":{\"\$type\":\"Embed\",\"title\":\"Harbour restoration, part two\",",
    )
    twin("embed-permission-nonstring", "reject/reject-embed-permission-nonstring.json", "[true]" to "[\"AllowForms\"]")
    twin(
        "embed-unknown-permission",
        "reject/reject-embed-unknown-permission.json",
        "\"allow-top-navigation\"" to "\"AllowScripts\"",
    )
    // 3.1 the tooltip trait (1112) — an ENVELOPE slot, so the twin also proves the trait is read
    // from the envelope rather than from inside `kind`.
    twin("tooltip-nonstring", "reject/reject-tooltip-nonstring.json", "\"tooltip\":42" to "\"tooltip\":\"Updated nightly.\"")
    // 3.6.9 Combobox (1113).
    twin(
        "combobox-allowfreetext-nonbool",
        "reject/reject-combobox-allowfreetext-nonbool.json",
        "\"allowFreeText\":\"yes\"" to "\"allowFreeText\":true",
        // The second defect described on [twin] — not part of what this vector pins.
        "\"onSubmit\":\"<closure>\"" to "\"onSubmit\":{\"\$type\":\"Chain\",\"ops\":[]}",
    )
    // 3.6.12 Tree (1120). The nested vector is the one that separates a host whose child walker
    // is looser than its root walker from one that runs the same reader at both.
    twin(
        "tree-item-missing-id",
        "reject/reject-tree-item-missing-id.json",
        "{\"label\":\"Goods\"}" to "{\"id\":\"goods\",\"label\":\"Goods\"}",
    )
    twin(
        "tree-item-missing-label",
        "reject/reject-tree-item-missing-label.json",
        "{\"id\":\"a\"}" to "{\"id\":\"a\",\"label\":\"A\"}",
    )
    twin(
        "tree-nested-item-missing-id",
        "reject/reject-tree-nested-item-missing-id.json",
        "{\"label\":\"Cocoa\"}" to "{\"id\":\"cocoa\",\"label\":\"Cocoa\"}",
    )
    // Phase 1855 (porting 1821) — a pipeline step naming its columns BOTH ways. Each vector gets
    // TWO twins, one per spelling kept, because the rule is "either, not both": a decoder that
    // refused every `cols` (or every `col`) would satisfy the vector and the canonical twin, and be
    // wrong in the direction the lenient-accept family exists to protect — the alias twin is what
    // catches that. The pipeline is held raw here, so each twin decoding proves the refusal was the
    // ambiguity and nothing else about the step.
    twin(
        "transform-project-columns-and-cols/keep-canonical",
        "reject/reject-transform-project-columns-and-cols.json",
        ",\"cols\":[{\"a\":\"dept\",\"b\":\"team\"}]" to "",
    )
    twin(
        "transform-project-columns-and-cols/keep-alias",
        "reject/reject-transform-project-columns-and-cols.json",
        "\"columns\":[{\"a\":\"dept\",\"b\":\"dept\"}]," to "",
    )
    twin(
        "transform-sort-key-column-and-col/keep-canonical",
        "reject/reject-transform-sort-key-column-and-col.json",
        ",\"col\":\"salary\"" to "",
    )
    twin(
        "transform-sort-key-column-and-col/keep-alias",
        "reject/reject-transform-sort-key-column-and-col.json",
        "\"column\":\"dept\"," to "",
    )
    runner.check("refusal-by-class/transform-window-orderby-column-and-col") {
        // No corpus vector carries this position, and it is checked because the reference decides
        // it with the SAME key reader as a sort key (one definition across both), so a surface
        // refusing the ambiguity at `sort` and admitting it at `window.orderBy` would disagree with
        // the reference on bytes the corpus simply has not written down yet. Derived from the sort
        // vector by swapping the step, so the document around it is the corpus's own.
        val sortVector = corpusText("reject/reject-transform-sort-key-column-and-col.json")
        val sortStep = "{\"\$type\":\"sort\",\"by\":[{\"column\":\"dept\",\"col\":\"salary\",\"dir\":\"asc\"}]}"
        if (!sortVector.contains(sortStep)) error("the sort vector no longer carries the step this probe rewrites")
        fun windowDoc(key: String) =
            sortVector.replace(
                sortStep,
                "{\"\$type\":\"window\",\"as\":\"rn\",\"fn\":\"rowNumber\",\"orderBy\":[$key],\"partitionBy\":[]}",
            )
        val e =
            runCatching { decodeNode(windowDoc("{\"column\":\"dept\",\"col\":\"salary\",\"dir\":\"asc\"}")) }
                .exceptionOrNull() as? FuaranDecodeException
                ?: error("a window orderBy key carrying both \"column\" and \"col\" was ACCEPTED")
        if (e.code != FuaranDecodeException.WRONG_TYPE || e.path != "\$.kind.source.pipeline") {
            error("expected WRONG_TYPE at \$.kind.source.pipeline, got ${e.code} at ${e.path}")
        }
        decodeNode(windowDoc("{\"column\":\"dept\",\"dir\":\"asc\"}"))
        decodeNode(windowDoc("{\"col\":\"dept\",\"dir\":\"asc\"}"))
    }

    // Phase 1962 (3.2) — single-select carries `value`, multi-select carries `values` and no
    // `value`. The one refusal gets a twin repairing exactly the presence rule: a `value` supplied
    // to the single-select.
    twin(
        "select-missing-value",
        "reject/reject-1962-select-missing-value.json",
        "\"label\":\"Region\"," to "\"label\":\"Region\",\"value\":{\"\$type\":\"State\",\"key\":\"region\"},",
    )
    val multiValueDoc = "lenient/lenient-1962-multiselect-value-dropped.json"
    runner.check("refusal-by-class/select-multiselect-value-dropped") {
        // The lenient half: a `value` beside `multiple` — the empty-Static placeholder older
        // emitters wrote (bare, and with `"value":null`) or a real binding — decodes, and decodes
        // to NO value: the same model the clean form produces, so nothing downstream can read a
        // binding no multi-select carries.
        val root = decodeNode(corpusText(multiValueDoc))
        val selects = (root.kind as Box).children.map { it.kind as Select }
        if (selects.size != 3) error("expected the three multi-selects, got ${selects.size}")
        for (s in selects) {
            if (!s.multiple) error("a multi-select decoded as single-select")
            if (s.value != null) error("the multi-select's `value` survived decode: ${s.value}")
            if (s.values == null) error("the multi-select's `values` was lost")
        }
    }
    runner.check("refusal-by-class/select-multiselect-malformed-value-still-refused") {
        // Dropped AFTER decode, never instead of it: a malformed binding in a multi-select's
        // `value` refuses exactly as any malformed binding does.
        val doc = corpusText(multiValueDoc)
        val bound = "\"value\":{\"\$type\":\"State\",\"defaultValue\":\"Auth\",\"key\":\"category-primary\"}"
        if (!doc.contains(bound)) error("the lenient vector no longer carries the binding this probe rewrites")
        val e =
            runCatching { decodeNode(doc.replace(bound, "\"value\":{\"\$type\":\"Nope\"}")) }
                .exceptionOrNull() as? FuaranDecodeException
                ?: error("a malformed `value` on a multi-select was ACCEPTED")
        if (!e.path.startsWith("\$.kind.children[2].kind.value")) {
            error("expected a refusal under \$.kind.children[2].kind.value, got ${e.code} at ${e.path}")
        }
    }

    runner.check("refusal-by-class/tree-item-depth-is-bounded-on-its-own-axis") {
        // 21.5. The at-max fixture and its past-the-bound twin are BOTH in the corpus, which
        // makes this the one pair needing no substitution — and the strongest form of the claim,
        // because an unbounded walker passes the first and an off-by-one fails it.
        decodeNode(corpusText("nodes/limit-tree-item-depth-at-max.json"))
        val e =
            runCatching { decodeNode(corpusText("reject/reject-limit-tree-item-depth.json")) }
                .exceptionOrNull() as? FuaranDecodeException
                ?: error("25 nested rows inside one node were ACCEPTED — the item axis is unbounded")
        if (e.code != FuaranDecodeException.LIMIT_EXCEEDED) {
            error("a too-deep hierarchy must be LIMIT_EXCEEDED, not ${e.code} at ${e.path}")
        }
        // The node axis cannot see this at all — the whole hierarchy is ONE node — so a host
        // reporting it from the node counter would be right for the wrong reason. The path names
        // a ROW, which only the item walk can produce.
        if (!e.path.contains(".children[")) error("the refusal must name the offending ROW, got ${e.path}")
    }

    // ----------------------------------------------------------------------- //
    // Phase 1099 — `Sparkline.source`'s float SEQUENCE elements are typed
    // ----------------------------------------------------------------------- //
    //
    // No corpus vector pins this yet (one is specified for the shared corpus alongside this
    // change), and the fixture that looks like it does — `spark-nonfinite-sentinel` — does not:
    // it proves the three §7 sentinels are ACCEPTED, which an entirely untyped slot also does, by
    // never looking at an element at all. These are the host tests that stand in the meantime,
    // and they stay afterwards, because they assert a pair one vector cannot: the canonical
    // `Static` envelope AND §3.6's bare-array coercion, which report at different paths.
    fun spark(source: String): Node = decodeNode("{\"id\":\"s\",\"kind\":{\"\$type\":\"Sparkline\",\"source\":$source}}")

    fun sparkRefusal(source: String): FuaranDecodeException =
        runCatching { spark(source) }.exceptionOrNull() as? FuaranDecodeException
            ?: error("a wrong-typed spark element was ACCEPTED: $source")

    runner.check("spark-elements/wrong-typed-element-refused-under-the-Static-envelope") {
        val e = sparkRefusal("{\"\$type\":\"Static\",\"value\":[1,\"lots\",3]}")
        if (e.code != FuaranDecodeException.WRONG_TYPE) error("expected WRONG_TYPE, got ${e.code} at ${e.path}")
        // The path must name the OFFENDING ELEMENT, and under the envelope it sits one level in —
        // the position the reference host reports. A refusal naming the slot alone would leave a
        // document of forty points saying only that one of them is wrong.
        if (e.path != "\$.kind.source.value[1]") error("expected \$.kind.source.value[1], got ${e.path}")
    }
    runner.check("spark-elements/wrong-typed-element-refused-under-the-bare-array-coercion") {
        // 3.6's shape coercion reaches the same slot by a shorter path, and a host that typed only
        // the envelope would accept this one silently — the coerced form is a model's first guess,
        // so it is the shape most likely to arrive.
        val e = sparkRefusal("[1,true,3]")
        if (e.code != FuaranDecodeException.WRONG_TYPE) error("expected WRONG_TYPE, got ${e.code} at ${e.path}")
        if (e.path != "\$.kind.source[1]") error("expected \$.kind.source[1], got ${e.path}")
    }
    runner.check("spark-elements/a-nested-composite-element-is-refused-too") {
        // An object or an array in an element position is the same defect wearing a shape a
        // number-only test would walk straight past.
        sparkRefusal("{\"\$type\":\"Static\",\"value\":[1,{\"n\":2},3]}")
        sparkRefusal("{\"\$type\":\"Static\",\"value\":[[1,2]]}")
    }
    runner.check("spark-elements/the-corrected-twin-decodes") {
        // The go-red half of every check above: the same documents with the one offending element
        // repaired must DECODE. Without it a decoder that refused every Sparkline passes all four.
        spark("{\"\$type\":\"Static\",\"value\":[1,2,3]}")
        spark("[1,2,3]")
    }
    runner.check("spark-elements/the-three-sentinels-survive-the-element-check") {
        // 7 at the ELEMENT position. The typed reader is the same one every float slot uses, so
        // the three exact spellings are admitted here exactly as they are at a scalar — and a fix
        // that typed elements by testing for a JSON number alone would break this fixture, which
        // is why it is asserted beside the refusals rather than left to the corpus leg.
        val node = decodeNode(corpusText("nodes/spark-nonfinite-sentinel.json"))
        val src = (node.kind as Sparkline).source as StaticBinding
        val items = (src.value as JsonArray).items
        if (items.size != 6) error("expected the six-element series, got ${items.size}")
    }
    runner.check("spark-elements/no-looser-non-finite-spelling-is-admitted") {
        // The accept SET is the contract. `Double.parseDouble` on the JVM is case-INSENSITIVE and
        // also takes `+Infinity`, the `1d` / `2.5f` suffixes, hex literals and surrounding
        // whitespace, so a parse-based element reader would admit a family of spellings the format
        // refuses — silently, with the value preserved.
        for (spelling in listOf("nan", "NAN", "+Infinity", "infinity", " NaN")) {
            val e = sparkRefusal("{\"\$type\":\"Static\",\"value\":[1,\"$spelling\",3]}")
            if (e.code != FuaranDecodeException.WRONG_TYPE) error("'$spelling': ${e.code} at ${e.path}")
        }
    }
    runner.check("spark-elements/the-two-read-compat-payloads-are-still-accepted") {
        // 5, indefinitely and not a migration window: every tree persisted or op-stream-logged
        // before the typed form carries one of these in this position, and both denote the EMPTY
        // feed. A typing change that refused them would break replay of every such tree, which is
        // the cost this leg exists to keep visible.
        spark("{\"\$type\":\"Static\",\"value\":null}")
        spark("{\"\$type\":\"Static\",\"value\":\"<opaque>\"}")
    }
    runner.check("spark-elements/but-an-arbitrary-string-payload-is-not") {
        // The go-red half of the read-compat leg. Without it, "a string is fine here" would be
        // indistinguishable from "these two enumerated sentinels are fine here", and the exception
        // would have quietly become a hole.
        val e = sparkRefusal("{\"\$type\":\"Static\",\"value\":\"lots\"}")
        if (e.code != FuaranDecodeException.WRONG_TYPE) error("expected WRONG_TYPE, got ${e.code} at ${e.path}")
    }
    runner.check("spark-elements/a-dynamic-binding-is-untouched") {
        // Only the `Static` payload is typed, exactly as the scalar slots are — the other
        // value-carrying arms are held raw because this projection never types them, and typing
        // them here would be a separate behaviour change with no fixture behind it.
        val node = spark("{\"\$type\":\"State\",\"key\":\"series\"}")
        if ((node.kind as Sparkline).source !is StateBinding) error("a State-bound series must survive untyped")
    }

    // ----------------------------------------------------------------------- //
    // WIRE_FORMAT.md §20 decode determinism, and §7.1's integer-slot accept set
    // ----------------------------------------------------------------------- //
    //
    // The corpus pins each row with a reject fixture and the leg above runs them. These
    // are the assertions the corpus cannot carry: the CORRECTED TWIN beside each refusal
    // — a refusal-only suite passes on a decoder that refuses everything — and the
    // TOTALITY property, which is about what this host THROWS rather than about what the
    // format admits.
    //
    // Two of the three defects were platform exceptions escaping a decoder that promises
    // a typed refusal. `"1e".toDouble()` threw a NumberFormatException from inside a slot
    // reader, nowhere near the malformed token. `toDouble().toInt()` did not throw at all
    // — it saturates — so 3000000000 became 2147483647 with no error anywhere.

    fun markdown(text: String): String =
        "{\"id\":\"markdown-1\",\"kind\":{\"\$type\":\"Markdown\",\"text\":\"$text\"}}"

    fun skeleton(rows: String): String = "{\"id\":\"skel-1\",\"kind\":{\"\$type\":\"Skeleton\",\"rows\":$rows}}"

    fun refusalCode(json: String): String =
        try {
            decodeNode(json)
            "ACCEPTED"
        } catch (e: FuaranDecodeException) {
            e.code
        } catch (e: JsonSyntaxException) {
            "INVALID_JSON"
        } catch (e: JsonLimitException) {
            "LIMIT_EXCEEDED"
        }

    runner.check("determinism/number-lexemes-outside-the-rfc-8259-grammar-are-syntax-errors") {
        // Each of these reached a slot reader before: `1e` and `1e+` as a
        // NumberFormatException — a platform exception outside the declared contract —
        // and `01` / `3.` not at all, because `Double.parseDouble` accepts both.
        for (lit in listOf("1e", "1e+", "01", "3.")) {
            val got = refusalCode(skeleton(lit))
            if (got != "INVALID_JSON") error("'$lit' must be INVALID_JSON, got $got")
        }
    }
    runner.check("determinism/every-well-formed-number-still-parses") {
        // The corrected twins. A grammar written one clause too tight refuses these, and
        // no reject fixture would notice.
        //
        // `2147483647` LEFT THIS LIST AT PHASE 1677 and did not lose its coverage.
        // These checks use `Skeleton.rows` as a convenient integer slot, and §21.9
        // gave that slot a VALUE ceiling of 10 000 — so the 32-bit upper boundary is
        // no longer an accept case there, and asserting that it is would be asserting
        // the bound away. It moved to the §21.9 block above, where it is required to
        // be LIMIT_EXCEEDED; that is a STRONGER statement about the grammar than this
        // one was, because a limit can only be reported on a value the reader
        // successfully parsed. `-2147483648` stays: §21.9 is an upper bound only, so
        // the lower boundary is still an ordinary accept. `10000` joins the list as
        // the at-the-bound document §21.2 rule 1 obliges every host to accept.
        for (lit in listOf("0", "3", "-3", "10000", "-2147483648")) {
            val got = refusalCode(skeleton(lit))
            if (got != "ACCEPTED") error("'$lit' must decode, got $got")
        }
    }
    runner.check("determinism/an-integral-float-spelling-decodes-at-an-integer-slot") {
        // §7.1 — `3.0` and `3` denote the same integer, so refusing the first refuses a
        // document whose intent is unambiguous, for its spelling.
        val got = refusalCode(skeleton("3.0"))
        if (got != "ACCEPTED") error("3.0 must decode at an integer slot, got $got")
    }
    runner.check("determinism/an-integer-slot-refuses-a-fraction-and-an-out-of-range-value") {
        // Not truncated, not saturated: both used to produce a value the author never
        // wrote, silently, which is the defect §20 closes one layer down in the syntax.
        for (lit in listOf("2.5", "1e10", "3000000000", "-3000000000")) {
            val got = refusalCode(skeleton(lit))
            if (got != FuaranDecodeException.WRONG_TYPE) error("'$lit' must be WRONG_TYPE, got $got")
        }
        // Since Phase 2286 an overflowing exponent never reaches the slot: the parse refuses it.
        val overflow = refusalCode(skeleton("1e400"))
        if (overflow != "INVALID_JSON") error("'1e400' must be INVALID_JSON, got $overflow")
    }
    runner.check("determinism/row-7-and-rule-5-number-tokens (Phase 2286)") {
        // §20.2 row 7 and §2 rule 5, both amended: an overflowing exponent, and an integer token
        // past 2^53 that is not the canonical float layout of its double, are refused.
        fun payload(lit: String) =
            "{\"id\":\"c\",\"kind\":{\"\$type\":\"Custom\",\"componentId\":\"c\",\"moduleId\":\"m\",\"props\":{\"n\":$lit}}}"
        for (lit in listOf("1e999", "-1e999", "9007199254740993", "-9007199254740993", "12345678901234567890", "100000000000000000", "36028797018963968")) {
            val got = refusalCode(payload(lit))
            if (got != "INVALID_JSON") error("'$lit' must be INVALID_JSON, got $got")
        }
        for (lit in listOf("1e-999", "9007199254740991", "9007199254740992", "9007199254740994", "10000000000000000", "36028797018963970")) {
            val got = refusalCode(payload(lit))
            if (got != "ACCEPTED") error("'$lit' must decode, got $got")
        }
    }
    runner.check("determinism/an-integer-slot-refuses-a-sentinel-string") {
        // §7 widens FLOAT slots to the three sentinels and nothing else. An integer has no
        // non-finite form, which is the case that makes the two accept sets
        // distinguishable rather than merely stated.
        val got = refusalCode(skeleton("\"NaN\""))
        if (got != FuaranDecodeException.WRONG_TYPE) {
            error("a sentinel at an integer slot must be WRONG_TYPE, got $got")
        }
    }
    runner.check("determinism/unpaired-surrogate-escapes-are-refused") {
        // §20.2 row 6. A Kotlin String is UTF-16, so this host could HOLD a lone half and
        // did — which is why the check sits on the escape TEXT, where a pair is still
        // distinguishable from two halves that happen to co-occur.
        for (text in listOf("\\ud83d", "\\ude00", "\\ud83d x \\ude00", "\\ud83dA")) {
            val got = refusalCode(markdown(text))
            if (got != "INVALID_JSON") error("'$text' must be INVALID_JSON, got $got")
        }
    }
    runner.check("determinism/a-well-formed-surrogate-pair-still-decodes") {
        // The corrected twin, and the one that matters most here: refusing every escape
        // would otherwise look like a fix.
        val got = refusalCode(markdown("Updated \\ud83d\\ude00 hourly."))
        if (got != "ACCEPTED") error("a well-formed pair must decode, got $got")
    }
    runner.check("determinism/a-signed-hex-quad-is-refused") {
        // `String.toIntOrNull(16)` accepts a LEADING SIGN, so a source `\u-abc` parsed as
        // −2748 and reached `code.toChar()`, where the JVM's narrowing conversion produced
        // an arbitrary code unit with no error anywhere.
        val got = refusalCode(markdown("\\u-abc"))
        if (got != "INVALID_JSON") error("a signed hex quad must be INVALID_JSON, got $got")
    }
    runner.check("determinism/a-repeated-member-is-refused") {
        // §20.2 row 1 — the row that changes what a document MEANS rather than whether it
        // is accepted. A LinkedHashMap put kept the LAST occurrence here; the reference
        // host kept the FIRST; neither raised anything.
        val got =
            refusalCode(
                "{\"id\":\"markdown-1\",\"id\":\"smuggled\",\"kind\":{\"\$type\":\"Markdown\",\"text\":\"x\"}}",
            )
        if (got != "INVALID_JSON") error("a repeated member must be INVALID_JSON, got $got")
    }
    runner.check("determinism/the-same-key-in-sibling-objects-is-not-a-repeat") {
        // Non-vacuity: two objects each carrying "id" is the ordinary shape of every tree.
        val got =
            refusalCode(
                "{\"id\":\"n\",\"kind\":{\"\$type\":\"Box\",\"role\":\"Group\"," +
                    "\"layout\":{\"\$type\":\"Flex\",\"direction\":\"Vertical\",\"wrap\":false}," +
                    "\"children\":[{\"id\":\"a\",\"kind\":{\"\$type\":\"Markdown\",\"text\":\"x\"}}," +
                    "{\"id\":\"b\",\"kind\":{\"\$type\":\"Markdown\",\"text\":\"y\"}}]}}",
            )
        if (got != "ACCEPTED") error("sibling objects sharing a key must decode, got $got")
    }
    runner.check("determinism/decoding-hostile-input-never-throws-an-untyped-exception") {
        // The cross-host decoder-fuzz totality assertion, extended to this surface. Every
        // input below is malformed; what is asserted is the CLASS of the failure and not
        // which one — an untyped platform exception escaping the decoder is the defect,
        // and it is the one this host actually had.
        val hostile =
            listOf(
                "", "   ", "{", "[", "{\"id\":", "\"unterminated", "1e", "01", "-", "+1", ".5",
                "{\"id\":\"x\",\"kind\":{\"\$type\":\"Markdown\",\"text\":\"\\ud83d\"}}",
                "{\"a\":1,\"a\":2}", "{} {}", "null", "true", "[[[[[[[[[[",
                "{\"id\":\"x\",\"kind\":{\"\$type\":\"Skeleton\",\"rows\":1e400}}",
                "{\"id\":\"x\",\"kind\":{\"\$type\":\"Skeleton\",\"rows\":\"NaN\"}}",
            ) + List(40) { "[".repeat(it * 20) + "]".repeat(it * 20) }
        for (input in hostile) {
            try {
                decodeNode(input)
            } catch (e: FuaranDecodeException) {
                // typed
            } catch (e: JsonSyntaxException) {
                // typed
            } catch (e: JsonLimitException) {
                // typed
            } catch (e: Throwable) {
                error("decodeNode threw an untyped ${e::class.simpleName} on '${input.take(40)}': ${e.message}")
            }
        }
    }

    // Phase 2301 — ONE corpus locator. Every harness resolves the corpus through `WireCorpus`, so a
    // Kotlin source spelling the corpus directory as a path literal is a second locator in the making:
    // the six that existed before it disagreed about which variables they honoured.
    runner.check("mount/an-InOnly-direction-is-refused") {
        // Phase 2331 — `InOnly` is a dialect extra of MountDirection (kept until Phase 2303's cut); the
        // IDL's ChannelDirection has OutOnly | TwoWay only, so the decoder refuses it as the reference
        // refuses any unknown direction. The document is reject-unknown-mount-direction with "InOnly".
        val doc =
            "{\"id\":\"x\",\"kind\":{\"\$type\":\"Mount\",\"scopeId\":\"g\",\"channel\":{\"direction\":\"InOnly\"}," +
                "\"capabilities\":[],\"onBubble\":\"<closure>\"},\"state\":{}," +
                "\"style\":{\"emphasis\":\"Normal\",\"tone\":\"Default\",\"weight\":\"Standard\"}}"
        val e =
            try {
                decodeNode(doc)
                error("an InOnly direction decoded")
            } catch (e: FuaranDecodeException) {
                e
            }
        if (e.code != FuaranDecodeException.UNKNOWN_DU_CASE || e.path != "\$.kind.channel.direction") {
            error("expected UNKNOWN_DU_CASE at \$.kind.channel.direction, got ${e.code} at ${e.path}")
        }
        // The corrected twin: the same document with an IDL direction decodes.
        val twin = decodeNode(doc.replace("\"InOnly\"", "\"TwoWay\""))
        if ((twin.kind as Mount).channel.direction != MountDirection.TwoWay) error("the TwoWay twin did not decode to TwoWay")
    }
    runner.check("carried/phase-2331-members-decode") {
        // Phase 2331 — the fourteen members the model now carries decode to typed values, and a wrong JSON
        // type or an unknown token on one is refused at that member's own path.
        val chart =
            "{\"id\":\"c\",\"kind\":{\"\$type\":\"Chart\",\"kind\":\"Bar\",\"source\":[],\"xField\":\"x\",\"yFields\":[\"y\"]," +
                "\"valueFormat\":{\"\$type\":\"Percent\"},\"xTitle\":\"Month\",\"yTitle\":\"Share\",\"subtitle\":\"2026\"," +
                "\"legendPosition\":\"None\",\"dataLabels\":\"Ends\",\"xScale\":\"Temporal\"}}"
        val c = decodeNode(chart).kind as Chart
        if (c.valueFormat != PercentNumberFormat(null) || c.xTitle != LiteralText("Month") || c.yTitle != LiteralText("Share") ||
            c.subtitle != LiteralText("2026") || c.legendPosition != ChartLegendPosition.None ||
            c.dataLabels != ChartDataLabels.Ends || c.xScale != ChartXScale.Temporal
        ) {
            error("chart members not carried: $c")
        }
        val grid =
            "{\"id\":\"g\",\"kind\":{\"\$type\":\"DataGrid\",\"source\":[],\"reorderable\":true,\"windowStateKey\":\"w\"," +
                "\"rowTotal\":{\"\$type\":\"State\",\"key\":\"n\"},\"columns\":[{\"label\":\"A\",\"kind\":{\"\$type\":\"Text\"}," +
                "\"sortable\":false,\"editable\":true}]}}"
        val g = decodeNode(grid).kind as DataGrid
        if (!g.reorderable || g.windowStateKey != "w" || (g.rowTotal as? StateBinding)?.key != "n" ||
            g.columns[0].sortable != false || g.columns[0].editable != true
        ) {
            error("grid members not carried: $g")
        }
        val drawing =
            "{\"id\":\"d\",\"kind\":{\"\$type\":\"Drawing\",\"style\":{},\"viewBox\":{\"minX\":0,\"minY\":0,\"width\":1,\"height\":1}," +
                "\"shapes\":[{\"\$type\":\"Label\",\"x\":0,\"y\":0,\"text\":\"t\",\"style\":{\"rotation\":45,\"tip\":\"hi\"}}]}}"
        val shape = (decodeNode(drawing).kind as Drawing).shapes[0] as LabelShape
        if (shape.style.rotation != 45.0 || shape.style.tip != LiteralText("hi")) error("draw style members not carried: $shape")
        fun refusal(json: String): Pair<String, String> =
            try {
                decodeNode(json)
                "ACCEPTED" to ""
            } catch (e: FuaranDecodeException) {
                e.code to e.path
            }
        val wrong =
            listOf(
                chart.replace("\"Ends\"", "\"Middle\"") to ("UNKNOWN_DU_CASE" to "\$.kind.dataLabels"),
                chart.replace("\"legendPosition\":\"None\"", "\"legendPosition\":3") to ("WRONG_TYPE" to "\$.kind.legendPosition"),
                grid.replace("\"reorderable\":true", "\"reorderable\":\"yes\"") to ("WRONG_TYPE" to "\$.kind.reorderable"),
                grid.replace("\"windowStateKey\":\"w\"", "\"windowStateKey\":1") to ("WRONG_TYPE" to "\$.kind.windowStateKey"),
                grid.replace("\"sortable\":false", "\"sortable\":0") to ("WRONG_TYPE" to "\$.kind.columns[0].sortable"),
                drawing.replace("\"rotation\":45", "\"rotation\":true") to ("WRONG_TYPE" to "\$.kind.shapes[0].style.rotation"),
            )
        for ((doc, want) in wrong) {
            val got = refusal(doc)
            if (got != want) error("expected $want, got $got")
        }
    }
    runner.check("phase-2574/select-groups-text-divider-lenient-lowerings") {
        val groupedSelect = decodeNode(corpusText("nodes/select-option-groups.json")).kind as Select
        if (groupedSelect.groups.size != 2 || groupedSelect.groups[0].label != "Trend") {
            error("unexpected Select.groups: ${groupedSelect.groups}")
        }
        val textNode =
            decodeNode("{\"id\":\"t\",\"kind\":{\"\$type\":\"Text\",\"text\":\"hello *literal*\"}}").kind as fuaran.ui.Text
        if (textNode.text != LiteralText("hello *literal*")) error("unexpected Text node: $textNode")
        val divider =
            decodeNode(
                "{\"id\":\"sep\",\"kind\":{\"${'$'}type\":\"Box\",\"children\":[],\"layout\":{\"${'$'}type\":\"Flex\",\"direction\":\"Vertical\"},\"role\":\"Separator\",\"heading\":\"OR\"}}",
            ).kind as Divider
        if (divider.label != LiteralText("OR") || divider.orientation != Orientation.Vertical) {
            error("unexpected lowered Divider: $divider")
        }
        val card =
            decodeNode("{\"id\":\"c\",\"kind\":{\"${'$'}type\":\"Box\",\"children\":[],\"layout\":{\"${'$'}type\":\"Auto\"},\"role\":\"Card\"}}")
        val cardBox = card.kind as Box
        if (cardBox.role != BoxRole.Section ||
            card.style?.surface != SurfaceRole.Region ||
            card.style?.appearance != Appearance.Outline
        ) {
            error("unexpected Card lowering: role=${cardBox.role} style=${card.style}")
        }
        val primaryBtn =
            decodeNode(
                "{\"id\":\"b\",\"kind\":{\"${'$'}type\":\"Button\",\"label\":\"Save\",\"onClick\":{\"${'$'}type\":\"Chain\",\"ops\":[]},\"variant\":\"Primary\"}}",
            )
        if (primaryBtn.style?.tone != ToneVariant.Brand || primaryBtn.style?.appearance != Appearance.Solid) {
            error("unexpected Button variant lift: ${primaryBtn.style}")
        }
        val srcDocEmbed =
            decodeNode("{\"id\":\"e\",\"kind\":{\"${'$'}type\":\"Embed\",\"srcDoc\":\"<p>hi</p>\",\"title\":\"Frame\"}}").kind as Embed
        if (srcDocEmbed.src != null || srcDocEmbed.srcDoc != "<p>hi</p>") {
            error("unexpected Embed.srcDoc: $srcDocEmbed")
        }
    }
    runner.check("locator/one-corpus-locator") {
        val offenders = WireCorpus.literalPathOffenders(WireCorpus.repoRoot())
        if (offenders.isNotEmpty()) {
            error(
                "the corpus directory is spelled as a path outside WireCorpus.kt; resolve it through " +
                    "WireCorpus.root():\n    " + offenders.joinToString("\n    "),
            )
        }
    }

    val decoded = nodeFixtures.size + lenientFixtures.size
    println()
    println("Per-NodeKind coverage (${coverage.size} distinct kinds across $decoded decoded fixtures):")
    for ((disc, n) in coverage) println("  %-16s %d".format(disc, n))

    println()
    println(
        "Families run: node-round-trip=${nodeFixtures.size} lenient-accept=${lenientFixtures.size} " +
            "reject=${rejectFixtures.size}",
    )
    // A leg that silently found no fixtures is a gate that checked nothing — the exact
    // failure shape the CI workflow's SKIP guard exists to catch, one level down.
    if (nodeFixtures.isEmpty() || lenientFixtures.isEmpty() || rejectFixtures.isEmpty()) {
        println("FAIL: a corpus family enumerated ZERO fixtures — the manifest or the filter is wrong")
        kotlin.system.exitProcess(1)
    }

    println()
    if (runner.failed == 0) {
        println("PASS: ${runner.passed} checks green ($decoded fixtures decoded with zero fallback-arm hits; ${rejectFixtures.size} rejects refused with the canonical code + path)")
    } else {
        println("FAIL: ${runner.failed} of ${runner.passed + runner.failed} checks failed")
        runner.failures.forEach { println("  - $it") }
        kotlin.system.exitProcess(1)
    }
}
