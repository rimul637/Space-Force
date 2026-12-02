package com.spaceforce.shooter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal class Art(private val context: Context) {
    private val cache = mutableMapOf<String, Bitmap>()

    @Synchronized
    fun get(name: String): Bitmap = cache.getOrPut(name) {
        context.assets.open("art/$name.webp").use {
            checkNotNull(BitmapFactory.decodeStream(it)) { "Unable to decode $name" }
        }
    }

    fun preload() {
        (0..7).forEach { get("ship_$it") }
        (0..14).forEach { get("enemy_$it") }
        (0..4).forEach { get("boss_$it") }
        (0..5).forEach { get("space_$it") }
        (0..3).forEach { get("flame_$it"); get("explosion_$it") }
        listOf("laser", "plasma", "shield", "missile", "asteroid", "pickup",
            "button", "pressed", "focused", "selected", "disabled", "panel", "warning").forEach { get(it) }
    }
}

internal class BattleView(
    context: Context,
    val battle: Combat,
    art: Art,
    private val updateHud: (Combat) -> Unit,
    private val finish: (Combat) -> Unit
) : View(context) {
    private val background = art.get("space_${battle.mission.chapter}")
    private val ship = art.get("ship_${battle.ship}")
    private val enemies = Array(15) { art.get("enemy_$it") }
    private val boss = art.get("boss_${battle.mission.chapter}")
    private val asteroid = art.get("asteroid")
    private val pickup = art.get("pickup")
    private val flames = Array(4) { art.get("flame_$it") }
    private val explosions = Array(4) { art.get("explosion_$it") }
    private val laser = art.get("laser")
    private val plasma = art.get("plasma")
    private val missile = art.get("missile")
    private val shield = art.get("shield")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private var left = 0f
    private var top = 0f
    private var scale = 1f
    private var shownTime = 0f
    private var lastFrame = 0L
    private var accumulator = 0f
    private var lastHud = -1f
    private var finishQueued = false
    private var endTime = 0f
    private var movePointer = -1
    private var pointerOffsetX = 0f
    private var pointerOffsetY = 0f
    var running = true
        set(value) {
            if (field == value) return
            field = value
            lastFrame = 0
            accumulator = 0f
            if (!value) {
                battle.stopAiming()
                movePointer = -1
            }
            invalidate()
        }
    private val stars = Random(561).run {
        FloatArray(325) { nextFloat() }
    }
    private val colors = intArrayOf(0xffff8c36.toInt(), 0xffffe5b0.toInt(), 0xff49ceff.toInt(),
        0xffd072ff.toInt(), 0xffb6bec9.toInt())
    private val pickupColors = intArrayOf(0xff55ff9c.toInt(), 0xff4fd2ff.toInt(), 0xffffd454.toInt(),
        0xffff795c.toInt(), 0xffe192ff.toInt(), 0xff9cfaff.toInt())
    private val pickupLabels = arrayOf("+", "S", "R", "D", "W", "E")

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w <= 0 || h <= 0) return
        scale = min(w / WORLD, h / 590f)
        left = (w - WORLD * scale) * .5f
        top = 0f
        battle.resize(h / scale)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val delta = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1e9f).coerceIn(0f, .08f)
        lastFrame = now
        if (running) {
            shownTime += delta
            accumulator += delta
            var loops = 0
            while (accumulator >= STEP && loops++ < 5) {
                if (battle.outcome == Outcome.RUNNING) battle.tick() else endTime += STEP
                accumulator -= STEP
            }
            if (battle.elapsed - lastHud > .075f || (battle.outcome != Outcome.RUNNING && !finishQueued)) {
                lastHud = battle.elapsed
                updateHud(battle)
            }
            if (battle.outcome != Outcome.RUNNING && endTime >= .85f && !finishQueued) {
                finishQueued = true
                finish(battle)
            }
        }

        val cover = max(width / background.width.toFloat(), height / background.height.toFloat())
        val drift = sin(shownTime * .09f) * 20
        val bw = background.width * cover + 42
        val bh = background.height * cover + 42
        rect.set((width - bw) / 2 + drift, (height - bh) / 2, (width + bw) / 2 + drift, (height + bh) / 2)
        paint.alpha = 255
        canvas.drawBitmap(background, null, rect, paint)
        canvas.drawColor(0x55000817)
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        drawCombat(canvas)
        canvas.restore()
        if (running && !finishQueued) postInvalidateOnAnimation()
    }

    private fun drawCombat(c: Canvas) {
        val t = shownTime
        for (i in 0 until stars.size step 5) {
            val y = (stars[i + 1] * battle.height + t * (24 + stars[i + 3] * 100)) % battle.height
            paint.color = Color.WHITE
            paint.alpha = (35 + stars[i + 4] * 145).toInt()
            c.drawCircle(stars[i] * WORLD, y, .6f + stars[i + 2] * 2f, paint)
        }
        paint.alpha = 255
        for (e in battle.enemies.items) if (e.active) {
            when {
                e.kind >= 30 -> {
                    sprite(c, boss, e.x, e.y, 270f, 0f)
                    if (e.timer < .24f && e.age > 1.8f) {
                        paint.color = 0xfff34b36.toInt()
                        paint.alpha = (90 + sin(t * 35) * 65).toInt()
                        c.drawCircle(e.x, e.y + 42, 17f, paint)
                        paint.alpha = 255
                    }
                }
                e.kind == 20 -> sprite(c, asteroid, e.x, e.y, e.radius * 2.65f, e.age * 39 + e.phase * 27)
                else -> {
                    if (e.kind == 5 || e.kind == 13) paint.alpha = (140 + sin(e.age * 3f) * 90).toInt()
                    sprite(c, enemies[e.kind], e.x, e.y, e.radius * 3.1f, e.vx * 12 * sin(e.age * 2))
                    paint.alpha = 255
                }
            }
        }
        for (shot in battle.friendly.items) if (shot.active) shot(c, shot, false)
        for (shot in battle.hostile.items) if (shot.active) shot(c, shot, true)
        for (item in battle.pickups.items) if (item.active) {
            sprite(c, pickup, item.x, item.y, 36f + sin(t * 8) * 3, 0f)
            paint.color = pickupColors[item.kind]
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 15f
            paint.isFakeBoldText = true
            c.drawText(pickupLabels[item.kind], item.x, item.y + 5, paint)
        }
        if (battle.outcome != Outcome.FAILED) {
            val flame = flames[(t * 27).toInt() % 4]
            sprite(c, flame, battle.x, battle.y + 49, 36f, battle.bank * .65f)
            sprite(c, ship, battle.x, battle.y - if (battle.flash > 0) 0f else 2f, 110f, battle.bank)
            if (battle.flash > 0f) sprite(c, laser, battle.x, battle.y - 42, 13f, battle.bank)
            if (battle.shield > 0f) sprite(c, shield, battle.x, battle.y, 125f + sin(t * 6) * 4, t * 22)
        } else {
            val frame = (endTime * 5).toInt().coerceIn(0, 3)
            sprite(c, explosions[frame], battle.x, battle.y, 83 + endTime * 147, 0f)
        }
        if (battle.specialFlash > 0) {
            paint.alpha = (battle.specialFlash * 250).toInt()
            sprite(c, shield, battle.x, battle.y, 75 + (.66f - battle.specialFlash) * 900, 0f)
        }
        for (p in battle.particles.items) if (p.active) {
            val fade = (1 - (p.age + endTime) / p.life).coerceIn(0f, 1f)
            paint.color = colors[p.kind]
            paint.alpha = (255 * fade).toInt()
            c.drawCircle(p.x + p.vx * endTime, p.y + p.vy * endTime, p.radius * (.4f + fade * .6f), paint)
        }
        paint.alpha = 255
    }

    private fun shot(c: Canvas, s: Entity, hostile: Boolean) {
        val bitmap = when {
            (!hostile && s.kind == 4) || (hostile && s.kind == 2) -> missile
            hostile -> plasma
            else -> laser
        }
        val angle = Math.toDegrees(kotlin.math.atan2(s.vx, -s.vy).toDouble()).toFloat()
        sprite(c, bitmap, s.x, s.y, s.radius * 2.3f, angle, if (bitmap === laser || bitmap === plasma) 40f else 26f)
    }

    private fun sprite(c: Canvas, bitmap: Bitmap, x: Float, y: Float, width: Float, rotation: Float, height: Float = 0f) {
        val h = if (height == 0f) width * bitmap.height / bitmap.width else height
        rect.set(x - width / 2, y - h / 2, x + width / 2, y + h / 2)
        c.save()
        c.rotate(rotation, x, y)
        c.drawBitmap(bitmap, null, rect, paint)
        c.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!running) return false
        val index = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (movePointer < 0) {
                movePointer = event.getPointerId(index)
                pointerOffsetX = battle.x - (event.getX(index) - left) / scale
                pointerOffsetY = battle.y - (event.getY(index) - top) / scale
            }
            MotionEvent.ACTION_MOVE -> {
                val active = event.findPointerIndex(movePointer)
                if (active >= 0) battle.aim((event.getX(active) - left) / scale + pointerOffsetX,
                    (event.getY(active) - top) / scale + pointerOffsetY)
            }
            MotionEvent.ACTION_CANCEL -> clearTouch()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(index) == movePointer) {
                clearTouch()
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
        }
        return true
    }

    private fun clearTouch() {
        battle.stopAiming()
        movePointer = -1
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        if (!running || !event.isFromSource(android.view.InputDevice.SOURCE_MOUSE)) return super.onHoverEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_MOVE -> battle.aim((event.x - left) / scale, (event.y - top) / scale)
            MotionEvent.ACTION_HOVER_EXIT -> battle.stopAiming()
        }
        return true
    }
}
