// SPDX-License-Identifier: Apache-2.0
// Copyright Diametrical Ltd.
package fuaran.core

import fuaran.ui.DispatchPolicy
import fuaran.ui.DispatchPolicy.Admitted
import fuaran.ui.DispatchPolicy.Egress
import fuaran.ui.FuaranException
import fuaran.ui.FuaranSession
import fuaran.ui.Json
import fuaran.ui.JsonArray
import fuaran.ui.JsonBool
import fuaran.ui.JsonObject
import fuaran.ui.JsonString
import fuaran.ui.JsonValue
import fuaran.ui.encode
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The driver-semantics family of the program wire specification, driven through
 * [FuaranSession.dispatch] (Phase 2131). Each scenario is a tree, an ordered event script and the
 * per-step trace a conformant loop produces from them.
 *
 * Every comparison reads only what this surface returned. The tree at each step is rebuilt from the
 * step's own delta in a SECOND session, so a delta that omitted a change diverges here instead of
 * being hidden by a re-read of the first.
 *
 * The corpus is a separate artefact. `FUARAN_PROGRAM_SPEC` names a checkout of it; failing that, one
 * beside this repository is used. A claimed corpus that cannot be read FAILS; only an unclaimed,
 * absent one skips.
 */
class DriverSemanticsTest {
    companion object {
        @BeforeClass
        @JvmStatic
        fun loadNative() = NativeLeg.loadOrSkip()
    }

    /** One step as this host saw it, or as the corpus recorded it. */
    private data class Observation(
        val tree: String,
        val effects: List<String>,
        val refused: Boolean,
        /** Compared only where a scenario names the host policy it presumes. */
        val denials: List<JsonValue>?,
    )

    private class Scenario(
        val name: String,
        val hostPolicy: String?,
        val tree: String,
        val events: List<JsonValue>,
        val expectation: List<JsonValue>,
    )

    private fun fixtures(): File {
        val declared = System.getenv("FUARAN_PROGRAM_SPEC").orEmpty()
        val roots = if (declared.isEmpty()) listOf("../fuaran-program-spec", "../../fuaran-program-spec") else listOf(declared)
        val found = roots.map { File(it, "wire-fixtures") }.firstOrNull { File(it, "manifest.json").isFile }
        check(found != null || declared.isEmpty()) { "FUARAN_PROGRAM_SPEC names no scenario corpus: $declared" }
        assumeTrue("SKIP: no driver scenario corpus beside this repository, and none is declared", found != null)
        return found!!
    }

    private fun JsonValue?.text(): String = (this as JsonString).value

    private fun JsonValue?.items(): List<JsonValue> = (this as JsonArray).items

    private fun scenarios(): List<Scenario> {
        val root = fixtures()
        val manifest = Json.parse(File(root, "manifest.json").readText()) as JsonObject
        return manifest["scenarios"].items()
            .map { it as JsonObject }
            .filter { it["family"].text() == "driver-semantics" }
            .map { entry ->
                val files = entry["files"] as JsonObject
                fun read(part: String) = File(root, files[part].text()).readText()
                Scenario(
                    name = entry["name"].text(),
                    hostPolicy = entry["hostPolicy"]?.text(),
                    tree = read("tree"),
                    events = Json.parse(read("events")).items(),
                    expectation = Json.parse(read("expectation")).items(),
                )
            }
    }

    /**
     * The policy a scenario's name denotes. A name this harness does not know is refused: running it
     * under another policy would report a scenario it could not evaluate as one it passed.
     */
    private fun policy(name: String?): DispatchPolicy =
        when (name) {
            null -> DispatchPolicy.Permissive
            "local-egress-only" -> DispatchPolicy(Admitted.All, Admitted.All, Egress.Local)
            else -> error("unknown host policy $name")
        }

    /** The recorded trace, its trees put through the core's codec so two spellings of one compare equal. */
    private fun expected(scenario: Scenario): List<Observation> =
        scenario.expectation.map { it as JsonObject }.map { step ->
            Observation(
                tree = FuaranSession.create(NativeBridge, step["tree"]!!.encode()).use { it.treeJson() },
                effects = step["effects"].items().map { it.text() },
                refused = (step["refused"] as JsonBool).value,
                denials = scenario.hostPolicy?.let { step["denials"].items() },
            )
        }

    private fun observed(scenario: Scenario): List<Observation> =
        FuaranSession.create(NativeBridge, scenario.tree).use { session ->
            session.setDispatchPolicy(policy(scenario.hostPolicy))
            val first = session.resolvedTreeJson()
            FuaranSession.create(NativeBridge, first).use { mirror ->
                val start = Observation(first, emptyList(), false, scenario.hostPolicy?.let { emptyList() })
                listOf(start) + scenario.events.map { step(scenario, session, mirror, it as JsonObject) }
            }
        }

    private fun step(scenario: Scenario, session: FuaranSession, mirror: FuaranSession, event: JsonObject): Observation {
        val payload = (event["payload"] as? JsonObject)?.members.orEmpty()
        val step =
            try {
                session.dispatch(event["nodeId"].text(), event["event"].text(), payload)
            } catch (e: FuaranException) {
                if (e.errorClass != "dispatch") throw e
                null
            }
        step?.delta?.forEach { mirror.applyOp(it.encode()) }
        assertEquals(session.resolvedTreeJson(), mirror.treeJson(), "${scenario.name}: the delta misses a change")
        return Observation(
            tree = mirror.treeJson(),
            effects = step?.effects.orEmpty().map { it.document },
            refused = step == null,
            denials = scenario.hostPolicy?.let { step?.effects.orEmpty().mapNotNull { it.denial } },
        )
    }

    @Test
    fun `every scenario is step identical`() {
        val scenarios = scenarios()
        assertTrue(scenarios.isNotEmpty(), "the corpus enumerates no driver-semantics scenario")
        for (scenario in scenarios) {
            val want = expected(scenario)
            val got = observed(scenario)
            assertEquals(want.size, got.size, "${scenario.name}: step count")
            want.zip(got).forEachIndexed { index, (w, g) -> assertEquals(w, g, "${scenario.name}, step $index") }
        }
        println("driver-semantics: ${scenarios.size} scenarios step-identical through the C-ABI")
    }

    /** A trace with one step altered must be told apart, or the comparison above proves nothing. */
    @Test
    fun `an altered trace diverges`() {
        for (scenario in scenarios()) {
            val want = expected(scenario)
            val last = want.last()
            val altered = want.dropLast(1) + last.copy(effects = last.effects + """{"kind":"Print"}""")
            assertNotEquals(altered, observed(scenario), scenario.name)
        }
    }
}
