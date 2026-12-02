package com.spaceforce.shooter

import org.junit.Assert.*
import org.junit.Test

class CombatTest {
    @Test
    fun campaignContainsExactlyFiftyDistinctValidMissions() {
        assertEquals((1..50).toList(), campaign.map { it.number })
        assertEquals(50, campaign.map { it.waves }.distinct().size)
        assertEquals(listOf(10, 20, 30, 40, 50), campaign.filter { it.objective == Objective.BOSS }.map { it.number })
        assertEquals((0..14).toSet(), campaign.flatMap { it.waves }.filter { it.formation != 'R' }.map { it.enemy }.toSet())
        assertTrue(campaign.all { mission ->
            mission.waves.all { it.count in 1..10 && it.enemy in enemySpecs.indices && it.formation in "VXLSR" } &&
                (mission.objective != Objective.CARRIER || mission.waves.any { it.enemy == 4 })
        })
    }

    @Test
    fun sweptCollisionCatchesFastProjectiles() {
        assertTrue(swept(0f, 0f, 0f, 100f, 5f, 50f, 6f))
        assertFalse(swept(0f, 0f, 0f, 100f, 7f, 50f, 6f))
        assertFalse(swept(0f, 0f, 0f, 100f, 0f, 110f, 6f))
        assertTrue(swept(2f, 2f, 2f, 2f, 3f, 3f, 2f))
    }

    @Test
    fun controlsAndOverriddenOrientationKeepShipInBounds() {
        val battle = Combat(campaign.first(), 0, listOf(0, 0, 0, 0))
        battle.resize(590f)
        battle.dx = -1
        battle.dy = 1
        repeat(150) { battle.tick() }
        assertEquals(24f, battle.x, .01f)
        assertEquals(512f, battle.y, .01f)
        battle.activateShield()
        assertTrue(battle.shield > 0)
        assertTrue(battle.energy < 70)
        repeat(4) { battle.special() }
        assertEquals(0, battle.charges)
    }

    @Test
    fun automatedPilotCanCompleteEveryMission() {
        val failures = mutableListOf<String>()
        for (mission in campaign) {
            val progress = mission.chapter.coerceAtMost(5)
            val fight = Combat(mission, mission.chapter, List(4) { progress })
            repeat(7200) { frame ->
                if (fight.outcome != Outcome.RUNNING) return@repeat
                val target = fight.boss ?: fight.enemies.items
                    .filter { it.active && it.kind < 20 && it.y in 18f..600f }
                    .maxByOrNull { (if (it.kind == 4 && mission.objective == Objective.CARRIER) 1000 else 0) + it.y }
                val threat = fight.hostile.items.any {
                    it.active && kotlin.math.abs(it.x - fight.x) < 60 &&
                        kotlin.math.abs(it.y - fight.y) < 130
                }
                if (threat) fight.activateShield()
                if (threat && fight.shield <= 0 && fight.charges > 0) fight.special()
                if (frame % 90 == 0 && fight.boss != null && fight.charges > 0) fight.special()
                val aim = target?.let { it.x + it.vx * 8 } ?: (if (frame % 240 < 120) 180f else 300f)
                fight.aim(aim, 665f)
                fight.tick()
            }
            if (fight.outcome != Outcome.COMPLETE) {
                failures += "${mission.number} ${fight.outcome} hp=${fight.hp} ${fight.objectiveDetail}"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
