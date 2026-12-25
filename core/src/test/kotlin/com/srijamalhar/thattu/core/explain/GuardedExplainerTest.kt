package com.srijamalhar.thattu.core.explain

import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.inspection.RoomType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.random.Random

class GuardedExplainerTest {

    private fun flat(rnd: Random? = null): List<EvidenceRecord> {
        val chain = EvidenceChain()
        var n = 0
        fun add(room: String, kind: TestKind, m: Measurement, defect: Double) {
            n++
            chain.append(
                EvidenceRecord(
                    id = "r$n", capturedAt = Instant.parse("2026-12-18T10:00:00Z").plusSeconds(n * 3_600L * (rnd?.nextInt(1, 40) ?: 1)),
                    room = room, location = "Spot $n", kind = kind, measurement = m, method = "test", calibration = null,
                    measurementConfidence = 0.9, defectConfidence = defect, mediaSha256 = emptyList(),
                    device = "iQOO 16", appVersion = "0.2.0", previousHash = chain.head,
                ),
            )
        }
        if (rnd == null) {
            add("Bathroom", TestKind.TAP, Measurement(0.93, "p_hollow"), 0.93)
            add("Bathroom", TestKind.DRAIN, Measurement(-4.2, "mm/m"), 0.8)
            add("Kitchen", TestKind.CRACK, Measurement(0.4, "mm"), 0.5)
            add("Bedroom", TestKind.TAP, Measurement(0.1, "p_hollow"), 0.1)
        } else {
            repeat(rnd.nextInt(1, 12)) {
                val room = RoomType.entries.random(rnd).recordName
                when (rnd.nextInt(4)) {
                    0 -> rnd.nextDouble().let { add(room, TestKind.TAP, Measurement(it, "p_hollow"), it) }
                    1 -> add(room, TestKind.DRAIN, Measurement(rnd.nextDouble(-15.0, 15.0), "mm/m"), rnd.nextDouble())
                    2 -> add(room, TestKind.CRACK, Measurement(rnd.nextDouble(0.05, 6.0), "mm"), rnd.nextDouble())
                    else -> add(room, TestKind.PONDING, Measurement(if (rnd.nextBoolean()) 1.0 else 0.0, "ponds"), rnd.nextDouble())
                }
            }
        }
        return chain.records
    }

    private class Canned(override val name: String, private vararg val answers: String?) : LanguageModel {
        var calls = 0
        override fun generate(prompt: String): String? = answers.getOrNull(calls++)
    }

    @Test
    fun withNoModelTheRulesExplainInPlainWords() {
        val e = GuardedExplainer(emptyList()).explain(flat())
        assertEquals(TemplateExplainer.ENGINE, e.engine)
        assertTrue(e.text, e.text.contains("bathroom is the worst room"))
        assertTrue(e.text, e.text.contains("93% likely hollow"))
        assertTrue(e.text, e.text.contains("2026-12-18"))
    }

    @Test
    fun theRuleTextAlwaysPassesTheFactFirewall() {
        val rnd = Random(14)
        repeat(500) {
            val records = flat(rnd)
            val text = TemplateExplainer.explain(records)
            val check = FactFirewall.check(text, records)
            assertTrue("unsupported ${check.unsupported} in: $text", check.accepted)
        }
    }

    @Test
    fun aModelAnswerThatKeepsToTheFactsIsUsed() {
        val honest = "Fix the bathroom first: a tile is 93% likely hollow and the drain slope is wrong, both found on 2026-12-18."
        val e = GuardedExplainer(listOf(Canned("gemini-nano", honest))).explain(flat())
        assertEquals("gemini-nano", e.engine)
        assertTrue(e.fromModel)
        assertEquals(honest, e.text)
    }

    @Test
    fun anInventedNumberIsRejectedAndTheNextEngineAnswers() {
        val liar = Canned("gemini-nano", "Your tile is 97% likely hollow; repairs cost 25000 rupees.", null)
        val honest = Canned("gemma-npu", "The bathroom tile is 93% likely hollow. Ask for it to be fixed first.")
        val e = GuardedExplainer(listOf(liar, honest)).explain(flat())
        assertEquals("gemma-npu", e.engine)
        assertEquals(1, e.rejections.size)
        assertTrue(e.rejections[0].unsupported.containsAll(listOf("97", "25000")))
    }

    @Test
    fun whenEveryModelMakesThingsUpTheRulesStillAnswer() {
        val liar = Canned("gemini-nano", "Found on 2026-11-02.", "It is 51% likely hollow.")
        val e = GuardedExplainer(listOf(liar)).explain(flat())
        assertFalse(e.fromModel)
        assertEquals(2, e.rejections.size)
    }

    @Test
    fun thePromptCarriesOnlyTheWorstFactsAndTheRules() {
        val p = ExplainPrompt.build(flat(), "Kannada")
        assertTrue(p.contains("in Kannada"))
        assertTrue(p.contains("Do not add, round or change any number"))
        assertTrue(p.indexOf("93% likely hollow") < p.indexOf("0.4 mm wide"))
        assertTrue(ExplainPrompt.facts(flat(Random(3))).size <= ExplainPrompt.MAX_FACTS)
    }
}
