package com.spaceforce.shooter

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal const val WORLD = 480f
internal const val STEP = 1f / 60
internal enum class Signal { FIRE, MISSILE, SHIELD, HIT, EXPLODE, POWER, CLEAR, FAILED, BOSS }
internal enum class Outcome { RUNNING, COMPLETE, FAILED }

internal class Entity {
    var active = false
    var kind = 0
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var origin = 0f
    var age = 0f
    var life = 0f
    var radius = 0f
    var hp = 0f
    var maxHp = 0f
    var phase = 0
    var timer = 0f

    fun reset(type: Int, px: Float, py: Float, dx: Float, dy: Float, size: Float, duration: Float) {
        active = true
        kind = type
        x = px
        y = py
        vx = dx
        vy = dy
        origin = px
        age = 0f
        life = duration
        radius = size
        hp = 0f
        maxHp = 0f
        phase = 0
        timer = 0f
    }
}

internal class Pool(size: Int) {
    val items = Array(size) { Entity() }
    private var cursor = 0
    fun add(type: Int, x: Float, y: Float, vx: Float, vy: Float, radius: Float, life: Float): Entity? {
        repeat(items.size) {
            val item = items[cursor]
            cursor = (cursor + 1) % items.size
            if (!item.active) {
                item.reset(type, x, y, vx, vy, radius, life)
                return item
            }
        }
        return null
    }
}

internal class Combat(
    val mission: Mission, val ship: Int, val upgrades: List<Int>,
    val signal: (Signal) -> Unit = {}
) {
    val enemies = Pool(70)
    val hostile = Pool(280)
    val friendly = Pool(110)
    val pickups = Pool(18)
    val particles = Pool(360)
    private val random = Random(mission.number * 1117)
    var height = 815f
        private set
    var x = WORLD / 2
        private set
    var y = 690f
        private set
    private var vx = 0f
    private var vy = 0f
    private var targetX = x
    private var targetY = y
    private var tracking = false
    var dx = 0
    var dy = 0
    val bank get() = vx * .047f
    val maxHp = 100f + ship * 3 + upgrades[1] * 16
    var hp = maxHp
        private set
    var score = 0
        private set
    var elapsed = 0f
        private set
    var outcome = Outcome.RUNNING
        private set
    var bossWarning = 0f
        private set
    var boss: Entity? = null
        private set
    var shield = 0f
        private set
    var energy = 100f
        private set
    var flash = 0f
        private set
    var specialFlash = 0f
        private set
    val maxEnergy = 100f + upgrades[3] * 15
    var charges = 3
        private set
    var wave = 0
        private set
    private var nextWave = 1.2f
    private var primary = .3f
    private var rapid = 0f
    private var boost = 0f
    private var invulnerable = 0f
    private var weapon = ship % 4
    private var kills = 0
    private var carrierKills = 0
    private var carrierDebt = 0
    private var retryCarrier = 0f
    private var defeatedBoss = false
    private val carrierTarget = mission.waves.sumOf { if (it.formation != 'R' && it.enemy == 4) it.count else 0 }
    private val fleetTarget = (mission.waves.sumOf { if (it.formation == 'R') 0 else it.count } * .55f).toInt()
    val objectiveDetail get() = when (mission.objective) {
        Objective.FLEET -> "$kills / $fleetTarget kills"
        Objective.CARRIER -> "$carrierKills / $carrierTarget carriers"
        Objective.BOSS -> bosses[mission.chapter]
        else -> "$wave / ${mission.waves.size} waves"
    }

    fun resize(newHeight: Float) {
        if (newHeight == height) return
        y = (y / height * newHeight).coerceIn(85f, newHeight - 87f)
        targetY = y
        height = newHeight
    }

    fun aim(horizontal: Float, vertical: Float) {
        targetX = horizontal.coerceIn(24f, WORLD - 24)
        targetY = vertical.coerceIn(86f, height - 78)
        tracking = true
    }

    fun stopAiming() {
        tracking = false
    }

    fun activateShield() {
        if (outcome != Outcome.RUNNING || energy < 38 || shield > 0) return
        energy -= 38
        shield = 2.4f + upgrades[3] * .35f
        signal(Signal.SHIELD)
    }

    fun special() {
        if (outcome != Outcome.RUNNING || charges == 0) return
        charges--
        specialFlash = .66f
        signal(Signal.MISSILE)
        for (i in -3..3) {
            friendly.add(4, x + i * 8, y - 18, i * 38f, -310f, 7f, 2.6f)?.hp = 24f + upgrades[0] * 5
        }
        hostile.items.forEach { it.active = false }
    }

    fun tick(dt: Float = STEP) {
        if (outcome != Outcome.RUNNING) return
        elapsed += dt
        shield = max(0f, shield - dt)
        rapid = max(0f, rapid - dt)
        boost = max(0f, boost - dt)
        flash = max(0f, flash - dt)
        specialFlash = max(0f, specialFlash - dt)
        invulnerable = max(0f, invulnerable - dt)
        energy = min(maxEnergy, energy + dt * 6)
        move(dt)
        schedule(dt)
        primary -= dt
        if (primary <= 0) fire()
        for (enemy in enemies.items) if (enemy.active) advanceEnemy(enemy, dt)
        for (shot in friendly.items) if (shot.active) advanceShot(shot, dt, false)
        for (shot in hostile.items) if (shot.active) advanceShot(shot, dt, true)
        for (drop in pickups.items) if (drop.active) {
            drop.y += dt * 93
            drop.age += dt
            if (drop.y > height + 30) drop.active = false
            if (drop.active && near(drop.x - x, drop.y - y, 35f)) collect(drop)
        }
        for (piece in particles.items) if (piece.active) {
            piece.x += piece.vx * dt
            piece.y += piece.vy * dt
            piece.age += dt
            piece.active = piece.age < piece.life
        }
        evaluateOutcome()
    }

    private fun move(dt: Float) {
        val speed = 400f + ship * 10 + upgrades[2] * 28
        val diagonal = if (dx != 0 && dy != 0) .707f else 1f
        val mouse = tracking && dx == 0 && dy == 0
        val desiredX = if (mouse) ((targetX - x) * 13f).coerceIn(-speed * 1.7f, speed * 1.7f) else dx * speed * diagonal
        val desiredY = if (mouse) ((targetY - y) * 13f).coerceIn(-speed * 1.7f, speed * 1.7f) else dy * speed * diagonal
        vx += (desiredX - vx) * min(1f, dt * 18)
        vy += (desiredY - vy) * min(1f, dt * 18)
        x = (x + vx * dt).coerceIn(24f, WORLD - 24)
        y = (y + vy * dt).coerceIn(86f, height - 78)
    }

    private fun schedule(dt: Float) {
        val current = mission.waves.getOrNull(wave)
        if (current != null && elapsed >= nextWave) {
            spawn(current)
            wave++
            nextWave = elapsed + mission.tempo
        }
        if (wave < mission.waves.size) return
        if (mission.boss && !defeatedBoss && boss == null && elapsed >= nextWave) {
            if (bossWarning <= 0f) {
                bossWarning = 1.75f
                signal(Signal.BOSS)
            } else {
                bossWarning -= dt
                if (bossWarning <= 0f) {
                    bossWarning = 0f
                    boss = enemies.add(30 + mission.chapter, WORLD / 2, -85f, 0f, 0f, 53f, 120f)?.apply {
                        hp = 370f + mission.chapter * 125
                        maxHp = hp
                        timer = 2.1f
                    }
                }
            }
        }
        if (mission.objective == Objective.CARRIER && carrierDebt > 0 && elapsed >= nextWave && elapsed >= retryCarrier) {
            spawn(Wave('L', 4, 1))
            carrierDebt--
            retryCarrier = elapsed + 2.5f
        }
    }

    private fun spawn(group: Wave) {
        repeat(group.count) { index ->
            val fraction = (index + 1f) / (group.count + 1f)
            val spread = abs(fraction - .5f)
            val asteroid = group.formation == 'R'
            val spec = enemySpecs[group.enemy]
            val startX = if (asteroid) 26 + fraction * 428 + random.nextFloat() * 32 - 16 else WORLD * fraction
            val offset = when (group.formation) {
                'V' -> spread * 188
                'X' -> index * 22f
                'S' -> (index % 2) * 55f + index * 9f
                'R' -> index * 31f
                else -> 0f
            }
            val size = if (asteroid) 13f + random.nextFloat() * 14 else spec.radius
            val side = when (group.formation) {
                'X' -> if (index % 2 == 0) -1f else 1f
                'S' -> 1f
                else -> 0f
            }
            enemies.add(if (asteroid) 20 else group.enemy, startX, -35 - offset, side,
                if (asteroid) 112f + group.enemy * 40 else spec.speed * (1 + mission.chapter * .05f), size, 45f)?.apply {
                hp = if (asteroid) 70f else spec.armor * (1 + mission.chapter * .13f)
                maxHp = hp
                phase = index
                timer = spec.cooldown * (.7f + random.nextFloat() * .6f)
            }
        }
    }

    private fun advanceEnemy(e: Entity, dt: Float) {
        e.age += dt
        if (e.kind >= 30) {
            advanceBoss(e, dt)
            return
        }
        e.y += e.vy * dt
        e.x = (e.origin + sin(e.age * (1.05f + e.kind % 5 * .19f) + e.phase * .37f) *
            (15 + abs(e.vx) * 54 + e.kind % 4 * 8) * if (e.vx < 0) -1 else 1).coerceIn(22f, WORLD - 22)
        if (e.kind == 7 && e.y in 30f..(height * .8f)) {
            e.origin += (x - e.x).coerceIn(-73f, 73f) * dt
        }
        e.timer -= dt
        if (e.kind != 20 && e.kind != 7 && e.y in 45f..(height * .7f) && e.timer <= 0f) {
            e.timer = enemySpecs[e.kind].cooldown / (1 + mission.chapter * .09f)
            when (e.kind) {
                0, 1, 2 -> hostile.add(0, e.x, e.y, (e.kind - 1) * 33f, 220f + e.kind * 35, 3.5f, 4f)
                3, 8, 14 -> volley(e.x, e.y, if (e.kind == 14) 2 else 1, 46f, 240f, 0)
                4, 6, 11 -> aimed(e.x, e.y, 172f, if (e.kind == 6) 1 else 2)
                5, 10, 12 -> aimed(e.x, e.y, 260f + e.kind * 4, 0)
                9, 13 -> volley(e.x, e.y, 1, 80f, 192f + e.kind * 4, 1)
            }
        }
        if (near(e.x - x, e.y - y, e.radius + 14f)) {
            damage(if (e.kind == 20) 20f else 17f)
            if (e.kind == 4 && mission.objective == Objective.CARRIER) carrierDebt++
            e.active = false
            burst(e.x, e.y, 10, e.kind % 4)
        } else if (e.y > height + 80 || e.age > e.life) {
            if (e.kind == 4 && mission.objective == Objective.CARRIER) carrierDebt++
            e.active = false
        }
    }

    private fun advanceBoss(e: Entity, dt: Float) {
        val style = e.kind - 30
        val stage = when {
            e.hp < e.maxHp * .32f -> 2
            e.hp < e.maxHp * .67f -> 1
            else -> 0
        }
        e.y += ((117f + sin(e.age * 1.2f) * 24 * stage) - e.y) * dt * 1.65f
        e.x = WORLD / 2 + sin(e.age * (.7f + style * .12f)) * (86 + style * 14 + stage * 13)
        e.timer -= dt
        if (e.timer <= 0f && e.age > 2.1f) {
            e.timer = 1.52f - stage * .29f
            e.phase++
            when (style) {
                0 -> volley(e.x, e.y + 30, 2 + stage, 49f, 245f, 0)
                1 -> {
                    aimed(e.x - 54, e.y, 215f, 2)
                    aimed(e.x + 54, e.y, 215f, 2)
                    if (stage > 0) volley(e.x, e.y, 2, 68f, 195f, 1)
                }
                2 -> volley(e.x + sin(e.age * 3) * 55, e.y + 23, 3 + stage, 67f, 190f + stage * 17, 1)
                3 -> {
                    repeat(3 + stage) { index ->
                        hostile.add(0, 35f + (e.phase * 61 + index * 105) % 414, e.y + 20, 0f, 305f, 5f, 5f)
                    }
                    aimed(e.x, e.y, 280f, 0)
                }
                else -> {
                    volley(e.x, e.y + 28, 3, 65f, 253f, 1)
                    if (e.phase % 2 == 0) aimed(e.x, e.y + 28, 241f, 2)
                    if (stage == 2) volley(e.x, e.y + 16, 2, 108f, 287f, 0)
                }
            }
        }
        if (near(e.x - x, e.y - y, 53f)) damage(27f)
    }

    private fun volley(x: Float, y: Float, spread: Int, gap: Float, speed: Float, type: Int) {
        for (i in -spread..spread) hostile.add(type, x + i * 7, y, i * gap, speed, 3.5f + type, 5f)
    }

    private fun aimed(sx: Float, sy: Float, speed: Float, type: Int) {
        val angle = atan2(y - sy, x - sx)
        hostile.add(type, sx, sy, cos(angle) * speed, sin(angle) * speed, 4f + type, 5f)
    }

    private fun fire() {
        primary = when (weapon) {
            1 -> .25f
            2 -> .11f
            3 -> .32f
            else -> .20f
        } * if (rapid > 0f) .58f else 1f
        val damage = (6f + ship * .4f + upgrades[0] * 2.2f) * if (boost > 0) 1.65f else 1f
        val start = if (weapon == 0 || weapon == 1) -1 else 0
        val step = if (weapon == 0) 2 else 1
        for (i in start..-start step step) {
            friendly.add(weapon, x + i * 15, y - 25, i * 75f, -720f, if (weapon == 3) 8f else 4f, 2f)
                ?.hp = damage * when (weapon) { 1 -> .8f; 3 -> 3f; else -> 1f }
        }
        flash = .065f
        signal(Signal.FIRE)
    }

    private fun advanceShot(s: Entity, dt: Float, enemyShot: Boolean) {
        val startX = s.x
        val startY = s.y
        s.age += dt
        if ((!enemyShot && s.kind == 4) || (enemyShot && s.kind == 2 && s.age < 1.45f)) {
            var tx = x
            var ty = y
            if (!enemyShot) {
                var nearest = Float.MAX_VALUE
                for (target in enemies.items) if (target.active && target.y > 0 && target.kind != 20) {
                    val distance = (target.x - s.x) * (target.x - s.x) + (target.y - s.y) * (target.y - s.y)
                    if (distance < nearest) {
                        nearest = distance
                        tx = target.x
                        ty = target.y
                    }
                }
                if (nearest == Float.MAX_VALUE) { tx = s.x; ty = -45f }
            }
            val angle = atan2(ty - s.y, tx - s.x)
            val speed = if (enemyShot) 235f else 510f
            s.vx += (cos(angle) * speed - s.vx) * dt * 4.2f
            s.vy += (sin(angle) * speed - s.vy) * dt * 4.2f
            if (s.age % .055f < dt) particles.add(4, s.x, s.y, -s.vx * .13f, -s.vy * .13f, 4f, .32f)
        }
        s.x += s.vx * dt
        s.y += s.vy * dt
        if (s.age >= s.life || s.x < -35 || s.x > WORLD + 35 || s.y < -100 || s.y > height + 70) {
            s.active = false
            return
        }
        if (enemyShot) {
            if (swept(startX, startY, s.x, s.y, x, y, s.radius + if (shield > 0) 38 else 13)) {
                damage(if (s.kind == 2) 16f else 10f)
                s.active = false
            }
            return
        }
        for (e in enemies.items) if (e.active && e.y > 0 &&
            swept(startX, startY, s.x, s.y, e.x, e.y, e.radius + s.radius)) {
            e.hp -= s.hp * (if ((e.kind == 8 || e.kind == 11) && e.hp > e.maxHp * .6f && s.kind != 4) .62f else 1f)
            s.active = false
            burst(s.x, s.y, 3, 1)
            if (e.hp <= 0) destroy(e)
            return
        }
    }

    private fun destroy(e: Entity) {
        e.active = false
        burst(e.x, e.y, if (e.kind >= 30) 110 else 16 + e.kind % 6, e.kind % 4)
        signal(Signal.EXPLODE)
        when {
            e.kind >= 30 -> {
                defeatedBoss = true
                boss = null
                score += 2400 + mission.chapter * 600
            }
            e.kind == 20 -> score += 35
            else -> {
                kills++
                if (e.kind == 4) carrierKills++
                score += 105 + e.kind * 17
            }
        }
        if (e.kind < 20 && (kills % 5 == 0 || e.kind == 4)) {
            pickups.add(random.nextInt(6), e.x, e.y, 0f, 0f, 12f, 8f)
        }
    }

    private fun collect(drop: Entity) {
        drop.active = false
        score += 60
        when (drop.kind) {
            0 -> hp = min(maxHp, hp + 28)
            1 -> shield = 4f
            2 -> rapid = 6f
            3 -> boost = 7f
            4 -> weapon = (weapon + 1) % 4
            5 -> {
                energy = min(maxEnergy, energy + 42)
                charges = min(5, charges + 1)
            }
        }
        burst(x, y, 16, 2)
        signal(Signal.POWER)
    }

    private fun damage(amount: Float) {
        if (shield > 0) {
            burst(x, y - 18, 5, 2)
            return
        }
        if (invulnerable > 0) return
        invulnerable = .43f
        hp = max(0f, hp - amount)
        signal(Signal.HIT)
        burst(x, y, 13, 0)
    }

    private fun burst(x: Float, y: Float, count: Int, palette: Int) {
        repeat(count) {
            val angle = random.nextFloat() * 6.283f
            val speed = 36 + random.nextFloat() * 225
            particles.add(palette, x, y, cos(angle) * speed, sin(angle) * speed,
                1.5f + random.nextFloat() * 5.5f, .18f + random.nextFloat() * .64f)
        }
    }

    private fun evaluateOutcome() {
        if (hp <= 0f) {
            outcome = Outcome.FAILED
            burst(x, y, 100, 0)
            signal(Signal.FAILED)
            return
        }
        if (wave < mission.waves.size || elapsed < nextWave) return
        val cleared = when (mission.objective) {
            Objective.BOSS -> defeatedBoss && elapsed >= nextWave + 2f
            Objective.SURVIVE, Objective.ASTEROIDS -> elapsed >= nextWave + 4f
            Objective.CARRIER -> carrierKills >= carrierTarget
            Objective.FLEET -> kills >= fleetTarget && !enemies.items.any { it.active && it.kind < 20 }
        }
        if (cleared) {
            outcome = Outcome.COMPLETE
            score += (hp * 10).toInt()
            signal(Signal.CLEAR)
        } else if (mission.objective == Objective.FLEET && !enemies.items.any { it.active && it.kind < 20 }) {
            outcome = Outcome.FAILED
            signal(Signal.FAILED)
        }
    }
}

private fun near(x: Float, y: Float, radius: Float): Boolean = x * x + y * y <= radius * radius

internal fun swept(ax: Float, ay: Float, bx: Float, by: Float, x: Float, y: Float, r: Float): Boolean {
    val dx = bx - ax
    val dy = by - ay
    val length = dx * dx + dy * dy
    val t = if (length == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / length).coerceIn(0f, 1f)
    return near(ax + t * dx - x, ay + t * dy - y, r)
}
