// SPDX-License-Identifier: Apache-2.0
// Copyright Diametrical Ltd.
package fuaran.core

import fuaran.ui.Box
import fuaran.ui.DispatchPolicy
import fuaran.ui.DispatchPolicy.Admitted
import fuaran.ui.FuaranException
import fuaran.ui.FuaranSession
import fuaran.ui.JsonString
import fuaran.ui.LiteralText
import fuaran.ui.Markdown
import fuaran.ui.decodeNode
import org.junit.BeforeClass
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Local dispatch against the live Rust core (Phase 2131): a control's action runs with nothing but
 * the session, and the host is handed what is left to perform. That the loop folds as the
 * specification says is [DriverSemanticsTest]'s claim.
 */
class DispatchRoundTripTest {
    companion object {
        @BeforeClass
        @JvmStatic
        fun loadNative() = NativeLeg.loadOrSkip()

        /** The seed the Swift surface's own dispatch tests use. */
        private const val TOGGLE =
            """{"id":"root","kind":{"${'$'}type":"Box","children":[""" +
                """{"id":"on","kind":{"${'$'}type":"Button","label":"On","onClick":{"${'$'}type":"Chain","ops":[""" +
                """{"${'$'}type":"SetState","key":"lamp","value":"lit"},""" +
                """{"${'$'}type":"Focus","nodeId":"readout"}]}}},""" +
                """{"id":"readout","kind":{"${'$'}type":"Markdown","text":{"${'$'}type":"Bound","binding":""" +
                """{"${'$'}type":"State","defaultValue":"dark","key":"lamp"}}}}],"layout":{"${'$'}type":"Auto"}}}"""
    }

    private fun readout(session: FuaranSession): String {
        val box = decodeNode(session.resolvedTreeJson()).kind as Box
        return ((box.children.last().kind as Markdown).text as LiteralText).text
    }

    @Test
    fun `a local toggle runs in the core`() {
        FuaranSession.create(NativeBridge, TOGGLE).use { session ->
            session.setDispatchPolicy(
                DispatchPolicy(
                    actions = Admitted.Only(listOf("Chain", "SetState", "Focus")),
                    effects = Admitted.Only(listOf("Focus")),
                ),
            )
            assertEquals("dark", readout(session))
            val step = session.dispatch("on", "click")
            assertEquals("lit", readout(session))
            assertTrue(step.delta.isNotEmpty())
            assertEquals(listOf("Focus"), step.toPerform.map { it.kind })
            assertEquals(JsonString("readout"), step.toPerform.single().members["nodeId"])
        }
    }

    @Test
    fun `an undeclared effect is reported and not handed over`() {
        FuaranSession.create(NativeBridge, TOGGLE).use { session ->
            session.setDispatchPolicy(DispatchPolicy(actions = Admitted.All))
            val step = session.dispatch("on", "click")
            assertEquals(listOf("""{"kind":"Focus","nodeId":"readout"}"""), step.effects.map { it.document })
            assertNotNull(step.effects.single().denial)
            assertTrue(step.toPerform.isEmpty())
        }
    }

    @Test
    fun `dispatch is denied until a policy is declared`() {
        FuaranSession.create(NativeBridge, TOGGLE).use { session ->
            val refusal = assertFailsWith<FuaranException> { session.dispatch("on", "click") }
            assertEquals("dispatch", refusal.errorClass)
            assertEquals("DispatchDenied", refusal.code)
            assertEquals("dark", readout(session))
        }
    }

    @Test
    fun `a policy naming an unknown action is refused`() {
        FuaranSession.create(NativeBridge, TOGGLE).use { session ->
            val refusal =
                assertFailsWith<FuaranException> {
                    session.setDispatchPolicy(DispatchPolicy(actions = Admitted.Only(listOf("Setstate"))))
                }
            assertEquals("request", refusal.errorClass)
        }
    }
}
