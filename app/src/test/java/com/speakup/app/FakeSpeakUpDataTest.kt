package com.speakup.app

import com.speakup.app.data.seed.CurriculumSeedData
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSpeakUpDataTest {

    @Test
    fun `b1 seed units contain three complete units with patterns and drills`() {
        val b1Units = CurriculumSeedData.seedUnits.filter { it.level == CefrLevel.B1 }
        assertEquals(3, b1Units.size)
        assertEquals(listOf("B1-1", "B1-2", "B1-3"), b1Units.map { it.id })

        b1Units.forEach { unit ->
            assertTrue("Unit ${unit.id} should have 3 patterns", unit.patterns.size == 3)
            unit.patterns.forEach { pattern ->
                assertEquals(3, pattern.examples.size)
            }
            assertTrue("Unit ${unit.id} should have 6+ drills", unit.drills.size >= 6)
            assertTrue("Unit ${unit.id} should have vocabulary", unit.vocabulary.isNotEmpty())
        }
    }

    @Test
    fun `seed drills cover diverse task types`() {
        val usedTaskTypes = CurriculumSeedData.seedUnits.flatMap { it.drills }.map { it.taskType }.toSet()
        assertTrue(TaskType.REPEAT_AFTER_ME in usedTaskTypes)
        assertTrue(TaskType.SENTENCE_TRANSFORM in usedTaskTypes)
        assertTrue(TaskType.QUICK_QA in usedTaskTypes)
        assertTrue(TaskType.PICTURE_DESCRIBE in usedTaskTypes)
        assertTrue(TaskType.STORYTELLING in usedTaskTypes)
        assertTrue(TaskType.DEBATE in usedTaskTypes)
        assertTrue(TaskType.ONE_MINUTE_CHALLENGE in usedTaskTypes)
        assertTrue(TaskType.FIX_THE_MISTAKE in usedTaskTypes)
    }
}
