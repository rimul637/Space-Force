package com.spaceforce.shooter

enum class Objective(val display: String) {
    FLEET("Destroy the enemy fleet"), SURVIVE("Survive the assault"),
    CARRIER("Destroy the armored carriers"), ASTEROIDS("Cross the asteroid field"),
    BOSS("Defeat the flagship")
}

data class Wave(val formation: Char, val enemy: Int, val count: Int)
data class Mission(val number: Int, val name: String, val objective: Objective, val tempo: Float, val waves: List<Wave>) {
    val chapter get() = (number - 1) / 10
    val boss get() = number % 10 == 0
}

internal val chapters = listOf("Blue Nebula", "Asteroid Belt", "Crimson Galaxy", "Dark Universe", "Final Galaxy")
internal val bosses = listOf("Titan Destroyer", "Iron Crusher", "Inferno Carrier", "Phantom Reaper", "Omega Mothership")
internal val ships = listOf("Viper-X", "Aurora", "Kestrel", "Arclight", "Helion", "Wraith", "Tempest", "Sovereign")
internal val shipCosts = listOf(0, 105, 190, 290, 420, 570, 740, 940)

private val missionData = """
First Contact|FLEET|2.9|V0:3 L1:3 V0:5
Ion Wake|SURVIVE|2.6|L1:4 S2:4 X0:5 L1:4
Broken Relay|FLEET|2.8|S3:3 V2:5 L0:5 X1:4
Deep Patrol|CARRIER|3.1|V0:4 L4:2 X1:5 V4:1
Signal Sweep|ASTEROIDS|2.5|R0:4 S2:4 R1:6 X3:4 R2:5
Glass Comet|FLEET|2.7|X2:5 V3:4 L5:3 S1:6
Azure Flank|SURVIVE|2.4|S5:4 X2:5 L3:4 V1:6 X0:5
The Crossing|ASTEROIDS|2.5|R0:5 X3:5 R2:7 L4:2 R0:4
Silent Dock|CARRIER|2.9|L4:2 X5:4 V3:5 L4:2 X1:4
Titan's Gate|BOSS|2.9|V2:4 X5:5 S3:4
Drift Corridor|ASTEROIDS|2.5|R0:6 S6:4 R2:5 L3:5 R0:7
Stone Swarm|FLEET|2.7|X6:5 R0:4 V7:5 S2:5 L1:6
Iron Convoy|CARRIER|2.9|R1:6 X4:2 L7:5 V4:2 S6:4
Shattered Moon|SURVIVE|2.5|R0:7 L8:4 V1:6 R0:6 S7:6 X2:5
Gravity Well|ASTEROIDS|2.4|R1:5 V8:5 R2:8 X6:5 R0:8
Crosscurrent|FLEET|2.7|L6:6 X3:5 S9:4 R1:5 V7:5
Crush Zone|SURVIVE|2.3|X7:5 R0:7 S8:5 V6:5 R2:7 L1:6
Hollow Rock|CARRIER|2.8|L4:2 R2:7 X8:6 V4:2 S9:5
Deeper Drift|ASTEROIDS|2.4|R2:8 X9:5 R0:6 V7:5 R1:8 S3:5
Iron Citadel|BOSS|2.7|R1:6 V8:5 X9:5 L6:4
Red Horizon|FLEET|2.6|V9:5 X0:6 L10:4 S3:6 V7:5
Solar Spray|SURVIVE|2.3|S9:6 X10:5 V1:7 L5:5 X2:6 S8:5
Fireline|CARRIER|2.7|X4:2 L10:5 S9:6 V4:2 L11:4
Cinder Pass|ASTEROIDS|2.4|R2:7 S10:6 R1:8 X7:5 R0:7 V9:5
Burning Orbit|FLEET|2.5|L11:5 S9:6 X10:6 V6:6 S1:6 X2:5
Scorched Wing|SURVIVE|2.3|X7:6 V11:4 L8:6 S10:5 R2:8 X3:6
Reactor Breach|CARRIER|2.6|V4:3 S11:5 X10:6 L4:2 X5:6
Prominence|FLEET|2.4|S12:5 L10:5 V9:7 X11:5 R0:7 V8:6
Crown of Ash|ASTEROIDS|2.3|R1:7 X12:5 R2:9 L11:5 R0:8 S9:6
Inferno Hold|BOSS|2.7|X11:5 S10:5 V12:5 R1:6
Dead Signal|FLEET|2.5|L5:6 S12:6 X13:4 V11:6 L3:7
Shadowline|SURVIVE|2.2|X12:5 S5:6 V13:5 L10:6 X7:7 S0:6
Black Vault|CARRIER|2.6|L4:3 X13:5 S5:6 V4:3 X11:5
Event Horizon|ASTEROIDS|2.3|R0:8 X13:5 R2:9 L12:6 R1:8 S7:6
Fading Echo|FLEET|2.4|S5:6 V12:6 L13:5 X11:6 V10:5 S9:6
Dead Reckoning|SURVIVE|2.2|L13:6 X7:7 S12:5 X5:6 R2:8 V8:6
Ghost Convoy|CARRIER|2.5|X4:3 V13:5 L5:7 S4:2 X12:6 V10:5
Umbra|ASTEROIDS|2.2|R2:9 S13:6 R1:9 V12:6 R0:9 X8:6
Last Light|FLEET|2.4|X13:6 L12:6 S11:6 V10:6 X5:7 S14:4
Phantom Watch|BOSS|2.5|S5:6 X12:6 V13:5 L14:4 R0:7
Vanguard|FLEET|2.4|V14:5 X12:7 S9:6 L13:6 V8:7 X10:6
Fleet Breaker|CARRIER|2.5|V4:3 L14:6 S13:6 X4:3 V11:6 L12:6
Outer Ring|ASTEROIDS|2.2|R0:9 V14:6 R2:9 X10:6 R1:9 S13:7
Strike Window|SURVIVE|2.1|X14:5 V11:7 S7:7 R1:8 L12:7 X13:6 S10:6
The Ion Wall|FLEET|2.3|L14:6 X12:7 S11:7 V13:6 X9:7 L10:6
Last Convoy|CARRIER|2.4|L4:3 X14:6 S13:6 V4:3 L12:7 X11:6
Core Debris|ASTEROIDS|2.1|R2:10 X14:6 R0:9 S13:7 R1:10 V12:7
Solar Siege|SURVIVE|2.1|S14:6 X12:7 V13:7 R2:8 L11:7 X10:7 S8:7
Fleet Zero|FLEET|2.2|X14:7 V13:7 S12:7 L11:7 X10:7 V9:7 S8:7
Omega Protocol|BOSS|2.4|V14:7 X13:7 R2:8 L12:6 S11:7
""".trimIndent()

internal val campaign = missionData.lines().mapIndexed { index, row ->
    val (name, objective, tempo, waveData) = row.split('|')
    Mission(index + 1, name, Objective.valueOf(objective), tempo.toFloat(), waveData.split(' ').map { token ->
        val (type, amount) = token.drop(1).split(':')
        Wave(token.first(), type.toInt(), amount.toInt())
    })
}

data class EnemySpec(val armor: Float, val speed: Float, val cooldown: Float, val radius: Float)
internal val enemySpecs = listOf(
    EnemySpec(8f, 67f, 3.1f, 10f), EnemySpec(11f, 110f, 2.9f, 11f),
    EnemySpec(15f, 78f, 2.7f, 13f), EnemySpec(22f, 53f, 2.3f, 15f),
    EnemySpec(66f, 18f, 2.8f, 22f), EnemySpec(14f, 79f, 3.2f, 12f),
    EnemySpec(27f, 51f, 2.3f, 17f), EnemySpec(10f, 145f, 8f, 11f),
    EnemySpec(26f, 56f, 2.1f, 17f), EnemySpec(30f, 47f, 2.2f, 19f),
    EnemySpec(21f, 93f, 1.9f, 13f), EnemySpec(37f, 54f, 2.6f, 18f),
    EnemySpec(29f, 57f, 1.8f, 15f), EnemySpec(34f, 70f, 2.1f, 17f),
    EnemySpec(49f, 46f, 1.85f, 21f)
)
