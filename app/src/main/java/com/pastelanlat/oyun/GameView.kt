package com.pastelanlat.oyun

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class GameView(
    context: Context,
    private val match: Match,
    private val deck: Deck,
    private val prefs: SharedPreferences,
    private val sounds: Sounds?
) : View(context) {

    var onThemeChanged: (() -> Unit)? = null
    var onBackStateChanged: ((Boolean) -> Unit)? = null

    private enum class Screen { HOME, SETUP, READY, TURN, SUMMARY, WINNER }
    private enum class Panel { NONE, THEMES, HELP, PAUSE }

    private var screen = Screen.HOME
    private var panel = Panel.NONE
    private var panelT = 0f
    private var panelAnim: ValueAnimator? = null

    private var soundOn = prefs.getBoolean("pr_sound", true)
    private var themeId = prefs.getString("pr_theme", "pastel")

    // Yerleşim
    private var areaLeft = 0f
    private var areaTop = 0f
    private var areaW = 0f
    private var areaH = 0f
    private var margin = 0f
    private var btn = 0f
    private val leftBtn = RectF()
    private val soundRect = RectF()
    private val themeRect = RectF()
    private var barBottom = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, 700, false)
    }
    private val tmp = RectF()
    private val hit = RectF()
    private val path = Path()

    private class Btn(val rect: RectF, val action: () -> Unit)
    private val buttons = mutableListOf<Btn>()
    private val panelButtons = mutableListOf<Btn>()

    // Kart animasyonu
    private var cardT = 1f
    private var lastResult: Result? = null
    private var flashT = 1f
    private var lastSecond = -1

    // Süre
    private var running = false
    private var lastTick = 0L
    private val ticker = object : Runnable {
        override fun run() {
            tick()
            if (running) postDelayed(this, 100)
        }
    }

    init {
        isHapticFeedbackEnabled = true
        Palette.theme = Themes.byId(themeId)
        sounds?.enabled = soundOn
    }

    // =====================================================================
    // Yaşam döngüsü ve süre
    // =====================================================================

    fun onHostResume() {
        running = true
        lastTick = System.nanoTime()
        removeCallbacks(ticker)
        postDelayed(ticker, 100)
        updateBack()
    }

    fun onHostPause() {
        tick()
        running = false
        removeCallbacks(ticker)
        if (screen == Screen.TURN && panel == Panel.NONE) showPanel(Panel.PAUSE)
    }

    private fun tick() {
        val now = System.nanoTime()
        val dt = (now - lastTick) / 1_000_000
        lastTick = now
        if (screen != Screen.TURN || panel != Panel.NONE || dt !in 0..2000) return
        match.remainingMs -= dt
        val sec = ((match.remainingMs + 999) / 1000).toInt()
        if (sec != lastSecond) {
            lastSecond = sec
            if (sec in 1..5) {
                sounds?.play(Sounds.Fx.NOTE, 0.6f, 1f + (5 - sec) * 0.08f)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        if (match.remainingMs <= 0) {
            match.remainingMs = 0
            timeUp()
        }
        invalidate()
    }

    private fun timeUp() {
        sounds?.play(Sounds.Fx.GAME_OVER)
        performHapticFeedback(HapticFeedbackConstants.REJECT)
        screen = Screen.SUMMARY
        updateBack()
    }

    // =====================================================================
    // Yerleşim
    // =====================================================================

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeLayout()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        computeLayout()
    }

    private fun computeLayout() {
        areaLeft = paddingLeft.toFloat()
        areaTop = paddingTop.toFloat()
        areaW = (width - paddingLeft - paddingRight).toFloat()
        areaH = (height - paddingTop - paddingBottom).toFloat()
        if (areaW <= 0f || areaH <= 0f) return
        margin = areaW * 0.05f
        btn = min(areaW * 0.115f, areaH * 0.065f)
        val cy = areaTop + margin * 0.8f + btn / 2f
        leftBtn.set(areaLeft + margin, cy - btn / 2f, areaLeft + margin + btn, cy + btn / 2f)
        val r = areaLeft + areaW - margin
        themeRect.set(r - btn, cy - btn / 2f, r, cy + btn / 2f)
        soundRect.set(themeRect.left - btn * 1.25f, themeRect.top, themeRect.left - btn * 0.25f, themeRect.bottom)
        barBottom = leftBtn.bottom + margin * 0.5f
    }

    private fun teamColor(t: Int) = Palette.block(if (t == 0) 0 else 2)

    // =====================================================================
    // Çizim
    // =====================================================================

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Palette.background)
        if (areaW <= 0f) computeLayout()
        if (areaW <= 0f) return
        buttons.clear()
        when (screen) {
            Screen.HOME -> drawHome(canvas)
            Screen.SETUP -> drawSetup(canvas)
            Screen.READY -> drawReady(canvas)
            Screen.TURN -> drawTurn(canvas)
            Screen.SUMMARY -> drawSummary(canvas)
            Screen.WINNER -> drawWinner(canvas)
        }
        panelButtons.clear()
        if (panel != Panel.NONE && panelT > 0f) drawPanel(canvas)
    }

    private fun drawTopButtons(canvas: Canvas, back: Boolean, pause: Boolean = false) {
        if (back || pause) {
            drawRoundButton(canvas, leftBtn)
            if (pause) drawPauseIcon(canvas, leftBtn) else drawBackIcon(canvas, leftBtn)
        }
        drawRoundButton(canvas, soundRect)
        drawSoundIcon(canvas, soundRect, soundOn)
        drawRoundButton(canvas, themeRect)
        drawThemeIcon(canvas, themeRect)
    }

    // ---------------- Ana sayfa ----------------

    private fun drawHome(canvas: Canvas) {
        drawTopButtons(canvas, back = false)
        val cx = areaLeft + areaW / 2f
        var y = areaTop + areaH * 0.2f
        // Logo: konuşma balonları
        val s = areaW * 0.16f
        paint.color = Palette.block(0)
        tmp.set(cx - s * 1.25f, y - s * 0.7f, cx + s * 0.15f, y + s * 0.35f)
        canvas.drawRoundRect(tmp, s * 0.35f, s * 0.35f, paint)
        paint.color = Palette.block(2)
        tmp.set(cx - s * 0.15f, y - s * 0.25f, cx + s * 1.25f, y + s * 0.8f)
        canvas.drawRoundRect(tmp, s * 0.35f, s * 0.35f, paint)
        textPaint.color = Palette.darker(Palette.block(0), 0.55f)
        textPaint.textSize = s * 0.55f
        canvas.drawText("?", cx - s * 0.55f, y - s * 0.17f + textPaint.textSize * 0.36f, textPaint)
        textPaint.color = Palette.darker(Palette.block(2), 0.55f)
        canvas.drawText("!", cx + s * 0.55f, y + s * 0.27f + textPaint.textSize * 0.36f, textPaint)
        y += s * 1.6f
        textPaint.color = Palette.text
        textPaint.textSize = areaW * 0.1f
        canvas.drawText("Pastel Anlat", cx, y, textPaint)
        y += areaW * 0.07f
        textPaint.color = Palette.textSoft
        textPaint.textSize = areaW * 0.042f
        canvas.drawText("Yasaklı kelimeleri kullanmadan anlat!", cx, y, textPaint)
        y += areaW * 0.14f

        val bw = areaW * 0.7f
        val bh = areaW * 0.16f
        if (match.active) {
            val r = RectF(cx - bw / 2f, y, cx + bw / 2f, y + bh)
            pill(canvas, r, "Devam Et", bh * 0.36f, true)
            buttons.add(Btn(r) { tap(); screen = Screen.READY; updateBack() })
            y += bh * 1.3f
            textPaint.color = Palette.textSoft
            textPaint.textSize = areaW * 0.038f
            canvas.drawText("${match.names[0]} ${match.scores[0]} – ${match.scores[1]} ${match.names[1]}", cx, y + textPaint.textSize * 0.4f, textPaint)
            y += areaW * 0.08f
        }
        val r2 = RectF(cx - bw / 2f, y, cx + bw / 2f, y + bh)
        pill(canvas, r2, "Yeni Oyun", bh * 0.36f, !match.active)
        buttons.add(Btn(r2) { tap(); screen = Screen.SETUP; updateBack() })
        y += bh * 1.3f
        val r3 = RectF(cx - bw / 2f, y, cx + bw / 2f, y + bh)
        pill(canvas, r3, "Nasıl Oynanır?", bh * 0.34f, false)
        buttons.add(Btn(r3) { tap(); showPanel(Panel.HELP) })

        textPaint.color = Palette.textSoft
        textPaint.textSize = areaW * 0.034f
        canvas.drawText("${deck.cards.size} kart · tek telefonda takım oyunu", cx, areaTop + areaH - margin, textPaint)
    }

    // ---------------- Ayarlar ----------------

    private fun drawSetup(canvas: Canvas) {
        drawTopButtons(canvas, back = true)
        val cx = areaLeft + areaW / 2f
        textPaint.color = Palette.text
        textPaint.textSize = btn * 0.45f
        canvas.drawText("Yeni Oyun", cx, leftBtn.centerY() + textPaint.textSize * 0.36f, textPaint)
        var y = barBottom + margin * 0.5f
        val cw = areaW - margin * 2f

        sectionTitle(canvas, "Takımlar (değiştirmek için dokun)", y)
        y += areaW * 0.06f
        val th = areaW * 0.15f
        for (t in 0..1) {
            val r = RectF(areaLeft + margin, y, areaLeft + margin + cw, y + th)
            drawCard(canvas, r, th * 0.3f)
            paint.color = teamColor(t)
            canvas.drawCircle(r.left + th * 0.5f, r.centerY(), th * 0.22f, paint)
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = Palette.text
            textPaint.textSize = th * 0.32f
            canvas.drawText(match.names[t], r.left + th * 0.95f, r.centerY() + textPaint.textSize * 0.36f, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            drawCycleIcon(canvas, r.right - th * 0.5f, r.centerY(), th * 0.18f, Palette.textSoft)
            buttons.add(Btn(r) { cycleName(t) })
            y += th + margin * 0.5f
        }
        y += margin * 0.4f
        sectionTitle(canvas, "Tur süresi", y)
        y += areaW * 0.06f
        y = chips(canvas, y, listOf("45 sn", "60 sn", "90 sn", "120 sn"), listOf(45, 60, 90, 120).indexOf(match.seconds)) {
            match.seconds = listOf(45, 60, 90, 120)[it]
        }
        sectionTitle(canvas, "Pas hakkı (her tur)", y)
        y += areaW * 0.06f
        y = chips(canvas, y, listOf("Yok", "3", "5", "Sınırsız"), listOf(0, 3, 5, -1).indexOf(match.passes)) {
            match.passes = listOf(0, 3, 5, -1)[it]
        }
        sectionTitle(canvas, "Kazanmak için puan", y)
        y += areaW * 0.06f
        y = chips(canvas, y, listOf("15", "30", "50", "75"), listOf(15, 30, 50, 75).indexOf(match.target)) {
            match.target = listOf(15, 30, 50, 75)[it]
        }
        val bh = areaW * 0.16f
        val by = maxOf(y + margin, areaTop + areaH - margin - bh)
        val r = RectF(cx - areaW * 0.35f, by, cx + areaW * 0.35f, by + bh)
        pill(canvas, r, "Başla", bh * 0.38f, true)
        buttons.add(Btn(r) {
            sounds?.play(Sounds.Fx.WIN, 0.5f)
            match.newMatch()
            screen = Screen.READY
            updateBack()
        })
    }

    private fun sectionTitle(canvas: Canvas, t: String, y: Float) {
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Palette.textSoft
        textPaint.textSize = areaW * 0.038f
        canvas.drawText(t, areaLeft + margin, y + textPaint.textSize, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun chips(canvas: Canvas, y: Float, labels: List<String>, sel: Int, onPick: (Int) -> Unit): Float {
        val n = labels.size
        val gap = margin * 0.4f
        val w = (areaW - margin * 2f - gap * (n - 1)) / n
        val h = areaW * 0.12f
        for (i in 0 until n) {
            val l = areaLeft + margin + i * (w + gap)
            val r = RectF(l, y, l + w, y + h)
            val on = i == sel
            paint.color = if (on) Palette.button else Palette.emptyCell
            canvas.drawRoundRect(r, h / 2f, h / 2f, paint)
            textPaint.color = if (on) Palette.darker(Palette.button, 0.68f) else Palette.text
            textPaint.textSize = fitText(labels[i], w * 0.85f, h * 0.36f)
            canvas.drawText(labels[i], r.centerX(), r.centerY() + textPaint.textSize * 0.36f, textPaint)
            buttons.add(Btn(r) { tap(); onPick(i); match.save() })
        }
        return y + h + margin * 0.9f
    }

    private fun cycleName(t: Int) {
        tap()
        var i = Names.all.indexOf(match.names[t])
        do { i = (i + 1) % Names.all.size } while (Names.all[i] == match.names[1 - t])
        match.names[t] = Names.all[i]
        match.save()
    }

    // ---------------- Sıra ekranı ----------------

    private fun drawScoreRow(canvas: Canvas, y: Float) {
        val cw = (areaW - margin * 3f) / 2f
        val h = areaW * 0.2f
        for (t in 0..1) {
            val l = areaLeft + margin + t * (cw + margin)
            val r = RectF(l, y, l + cw, y + h)
            drawCard(canvas, r, h * 0.22f)
            if (t == match.team && screen == Screen.READY) {
                strokePaint.color = teamColor(t)
                strokePaint.strokeWidth = h * 0.05f
                canvas.drawRoundRect(r, h * 0.22f, h * 0.22f, strokePaint)
            }
            paint.color = teamColor(t)
            canvas.drawCircle(r.left + h * 0.3f, r.top + h * 0.3f, h * 0.1f, paint)
            textPaint.color = Palette.textSoft
            textPaint.textSize = fitText(match.names[t], cw - h * 0.6f, h * 0.17f)
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(match.names[t], r.left + h * 0.5f, r.top + h * 0.36f, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.color = Palette.text
            textPaint.textSize = h * 0.4f
            canvas.drawText(match.scores[t].toString(), r.centerX(), r.top + h * 0.82f, textPaint)
        }
    }

    private fun drawReady(canvas: Canvas) {
        drawTopButtons(canvas, back = true)
        val cx = areaLeft + areaW / 2f
        textPaint.color = Palette.textSoft
        textPaint.textSize = btn * 0.38f
        canvas.drawText("Hedef ${match.target} puan", cx, leftBtn.centerY() + textPaint.textSize * 0.36f, textPaint)
        var y = barBottom + margin * 0.6f
        drawScoreRow(canvas, y)
        y += areaW * 0.2f + areaH * 0.08f
        textPaint.color = Palette.textSoft
        textPaint.textSize = areaW * 0.045f
        canvas.drawText("Sıra", cx, y, textPaint)
        y += areaW * 0.12f
        textPaint.color = if (Palette.dark) Palette.lighter(teamColor(match.team), 0.2f) else Palette.darker(teamColor(match.team), 0.35f)
        textPaint.textSize = fitText(match.names[match.team], areaW * 0.85f, areaW * 0.11f)
        canvas.drawText(match.names[match.team], cx, y, textPaint)
        y += areaW * 0.12f
        textPaint.color = Palette.text
        textPaint.textSize = areaW * 0.042f
        for (ln in wrap("Anlatıcı telefonu alsın. Takım arkadaşları ekranı görmesin, rakip takımdan biri yasaklı kelimeleri kontrol etsin.", areaW * 0.82f)) {
            canvas.drawText(ln, cx, y, textPaint); y += textPaint.textSize * 1.45f
        }
        val bh = areaW * 0.17f
        val by = areaTop + areaH - margin - bh
        val r = RectF(cx - areaW * 0.36f, by, cx + areaW * 0.36f, by + bh)
        pill(canvas, r, "Hazırım, Başla!", bh * 0.34f, true)
        buttons.add(Btn(r) { beginTurn() })
    }

    private fun beginTurn() {
        sounds?.play(Sounds.Fx.HINT)
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        match.startTurn(deck)
        lastSecond = -1
        lastResult = null
        screen = Screen.TURN
        lastTick = System.nanoTime()
        cardIn()
        updateBack()
    }

    // ---------------- Tur (kart) ekranı ----------------

    private fun drawTurn(canvas: Canvas) {
        drawTopButtons(canvas, back = false, pause = true)
        val cx = areaLeft + areaW / 2f
        // Puan ve takım
        textPaint.color = Palette.text
        textPaint.textSize = btn * 0.4f
        val title = "${match.names[match.team]}  ${if (match.turnPoints >= 0) "+" else ""}${match.turnPoints}"
        textPaint.textSize = fitText(title, soundRect.left - leftBtn.right - margin, btn * 0.4f)
        canvas.drawText(title, (leftBtn.right + soundRect.left) / 2f, leftBtn.centerY() + textPaint.textSize * 0.36f, textPaint)

        // Süre çubuğu
        val total = match.seconds * 1000f
        val frac = (match.remainingMs / total).coerceIn(0f, 1f)
        val by = barBottom + margin * 0.3f
        val bh = areaW * 0.045f
        paint.color = Palette.emptyCell
        tmp.set(areaLeft + margin, by, areaLeft + areaW - margin, by + bh)
        canvas.drawRoundRect(tmp, bh / 2f, bh / 2f, paint)
        val low = match.remainingMs <= 10_000
        paint.color = if (low) Palette.block(6) else teamColor(match.team)
        tmp.set(areaLeft + margin, by, areaLeft + margin + (areaW - margin * 2f) * frac, by + bh)
        if (frac > 0f) canvas.drawRoundRect(tmp, bh / 2f, bh / 2f, paint)
        val sec = ((match.remainingMs + 999) / 1000).toInt()
        textPaint.color = if (low) Palette.darker(Palette.block(6), 0.2f) else Palette.textSoft
        textPaint.textSize = areaW * 0.06f
        canvas.drawText("$sec", cx, by + bh + textPaint.textSize * 1.3f, textPaint)

        // Kart
        val cardTop = by + bh + areaW * 0.13f
        val btnH = areaW * 0.2f
        val btnTop = areaTop + areaH - margin - btnH
        val cardBottom = btnTop - margin
        val c = match.current
        if (c >= 0) {
            val card = deck.cards[c]
            val slide = (1f - cardT) * areaW * 0.6f
            val alpha = (cardT * 255).toInt().coerceIn(0, 255)
            val save = canvas.saveLayerAlpha(null, alpha)
            canvas.translate(slide, 0f)
            val r = RectF(areaLeft + margin, cardTop, areaLeft + areaW - margin, cardBottom)
            drawCard(canvas, r, areaW * 0.06f)
            // Üst bant: kelime
            val headH = r.height() * 0.3f
            paint.color = Palette.mix(Palette.card, teamColor(match.team), 0.55f)
            path.reset()
            val rad = areaW * 0.06f
            path.addRoundRect(RectF(r.left, r.top, r.right, r.top + headH), floatArrayOf(rad, rad, rad, rad, 0f, 0f, 0f, 0f), Path.Direction.CW)
            canvas.drawPath(path, paint)
            textPaint.color = Palette.darker(teamColor(match.team), 0.6f)
            textPaint.textSize = fitText(card.word.uppercase(java.util.Locale("tr")), r.width() * 0.86f, headH * 0.38f)
            canvas.drawText(card.word.uppercase(java.util.Locale("tr")), r.centerX(), r.top + headH / 2f + textPaint.textSize * 0.36f, textPaint)
            // Yasaklı kelimeler
            textPaint.color = Palette.textSoft
            textPaint.textSize = areaW * 0.034f
            canvas.drawText("YASAK KELİMELER", r.centerX(), r.top + headH + r.height() * 0.08f, textPaint)
            val lineH = (r.height() - headH - r.height() * 0.14f) / 5f
            for ((k, b) in card.banned.withIndex()) {
                val ly = r.top + headH + r.height() * 0.12f + lineH * k + lineH / 2f
                textPaint.color = Palette.text
                textPaint.textSize = fitText(b, r.width() * 0.8f, min(lineH * 0.5f, areaW * 0.065f))
                canvas.drawText(b, r.centerX(), ly + textPaint.textSize * 0.36f, textPaint)
            }
            canvas.restoreToCount(save)
        }
        // Sonuç parlaması
        val lr = lastResult
        if (lr != null && flashT < 1f) {
            val col = when (lr) { Result.DOGRU -> Palette.block(3); Result.YASAK -> Palette.block(6); Result.PAS -> Palette.block(5) }
            paint.color = col
            paint.alpha = ((1f - flashT) * 110).toInt()
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.alpha = 255
        }
        // Düğmeler
        val gap = margin * 0.5f
        val w = (areaW - margin * 2f - gap * 2f) / 3f
        val labels = arrayOf("Yasak", "Pas", "Doğru")
        val cols = intArrayOf(Palette.block(6), Palette.block(5), Palette.block(3))
        for (k in 0..2) {
            val l = areaLeft + margin + k * (w + gap)
            val r = RectF(l, btnTop, l + w, btnTop + btnH)
            val enabled = k != 1 || match.passesLeft != 0
            val base = if (enabled) cols[k] else Palette.emptyCell
            paint.color = Palette.darker(base, 0.12f)
            tmp.set(r.left, r.top + btnH * 0.06f, r.right, r.bottom + btnH * 0.06f)
            canvas.drawRoundRect(tmp, btnH * 0.28f, btnH * 0.28f, paint)
            paint.color = base
            canvas.drawRoundRect(r, btnH * 0.28f, btnH * 0.28f, paint)
            textPaint.color = if (enabled) Palette.darker(base, 0.65f) else Palette.textSoft
            textPaint.textSize = btnH * 0.24f
            canvas.drawText(labels[k], r.centerX(), r.centerY() - btnH * 0.02f, textPaint)
            textPaint.textSize = btnH * 0.15f
            val sub = when (k) {
                0 -> "−1"
                1 -> if (match.passesLeft < 0) "sınırsız" else "${match.passesLeft} hak"
                else -> "+1"
            }
            canvas.drawText(sub, r.centerX(), r.centerY() + btnH * 0.25f, textPaint)
            val res = when (k) { 0 -> Result.YASAK; 1 -> Result.PAS; else -> Result.DOGRU }
            buttons.add(Btn(r) { answer(res) })
        }
    }

    private fun answer(r: Result) {
        if (cardT < 0.6f) return
        if (!match.answer(r, deck)) {
            sounds?.play(Sounds.Fx.WRONG, 0.5f)
            performHapticFeedback(HapticFeedbackConstants.REJECT)
            return
        }
        when (r) {
            Result.DOGRU -> { sounds?.play(Sounds.Fx.PLACE, 1f, 1f + minOf(match.turnCorrect, 8) * 0.03f); performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
            Result.YASAK -> { sounds?.play(Sounds.Fx.WRONG); performHapticFeedback(HapticFeedbackConstants.REJECT) }
            Result.PAS -> sounds?.play(Sounds.Fx.ERASE)
        }
        lastResult = r
        flashT = 0f
        animateValue(350, LinearInterpolator()) { flashT = it }
        cardIn()
    }

    private fun cardIn() {
        cardT = 0f
        animateValue(220) { cardT = it }
    }

    // ---------------- Tur özeti ----------------

    private fun drawSummary(canvas: Canvas) {
        val cx = areaLeft + areaW / 2f
        var y = areaTop + margin * 1.5f
        textPaint.color = Palette.text
        textPaint.textSize = areaW * 0.075f
        canvas.drawText("Süre doldu!", cx, y + textPaint.textSize, textPaint)
        y += textPaint.textSize * 1.6f
        textPaint.color = Palette.textSoft
        textPaint.textSize = areaW * 0.042f
        canvas.drawText(match.names[match.team], cx, y, textPaint)
        y += areaW * 0.05f
        // Özet kutuları
        val gap = margin * 0.5f
        val w = (areaW - margin * 2f - gap * 2f) / 3f
        val h = areaW * 0.2f
        val vals = intArrayOf(match.turnCorrect, match.turnBanned, match.turnPoints)
        val labs = arrayOf("Doğru", "Yasak", "Puan")
        val cols = intArrayOf(Palette.block(3), Palette.block(6), teamColor(match.team))
        for (k in 0..2) {
            val l = areaLeft + margin + k * (w + gap)
            val r = RectF(l, y, l + w, y + h)
            paint.color = Palette.mix(Palette.card, cols[k], 0.45f)
            canvas.drawRoundRect(r, h * 0.25f, h * 0.25f, paint)
            textPaint.color = Palette.darker(cols[k], 0.6f)
            textPaint.textSize = h * 0.38f
            val v = if (k == 2 && vals[k] > 0) "+${vals[k]}" else vals[k].toString()
            canvas.drawText(v, r.centerX(), r.top + h * 0.52f, textPaint)
            textPaint.textSize = h * 0.17f
            canvas.drawText(labs[k], r.centerX(), r.top + h * 0.82f, textPaint)
        }
        y += h + margin
        // Kelime listesi (dokununca sonuç değişir, yanlış basılanlar düzeltilsin)
        textPaint.color = Palette.textSoft
        textPaint.textSize = areaW * 0.032f
        canvas.drawText("Yanlış basılan varsa üzerine dokunup düzelt", cx, y, textPaint)
        y += margin * 0.6f
        val bh = areaW * 0.16f
        val listBottom = areaTop + areaH - margin * 2f - bh
        val items = match.turnCards
        val rowH = min(areaW * 0.085f, (listBottom - y) / maxOf(1, (items.size + 1) / 2))
        val colW = (areaW - margin * 2f - gap) / 2f
        for ((i, it) in items.withIndex()) {
            val col = i % 2
            val row = i / 2
            val l = areaLeft + margin + col * (colW + gap)
            val t = y + row * rowH
            if (t + rowH > listBottom) break
            val r = RectF(l, t + rowH * 0.08f, l + colW, t + rowH * 0.92f)
            val c = when (it.second) { Result.DOGRU -> Palette.block(3); Result.YASAK -> Palette.block(6); Result.PAS -> Palette.emptyCell }
            paint.color = Palette.mix(Palette.card, c, 0.5f)
            canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, paint)
            val mark = when (it.second) { Result.DOGRU -> "✓"; Result.YASAK -> "✕"; Result.PAS -> "→" }
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = Palette.text
            textPaint.textSize = r.height() * 0.45f
            canvas.drawText(mark, r.left + r.height() * 0.35f, r.centerY() + textPaint.textSize * 0.36f, textPaint)
            val word = deck.cards[it.first].word
            textPaint.textSize = fitText(word, r.width() - r.height() * 1.2f, r.height() * 0.42f)
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(word, r.left + r.height() * 0.95f, r.centerY() + textPaint.textSize * 0.36f, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            buttons.add(Btn(r) {
                tap()
                val next = when (it.second) { Result.DOGRU -> Result.YASAK; Result.YASAK -> Result.PAS; Result.PAS -> Result.DOGRU }
                match.turnCards[i] = it.first to next
            })
        }
        val by = areaTop + areaH - margin - bh
        val r = RectF(cx - areaW * 0.35f, by, cx + areaW * 0.35f, by + bh)
        pill(canvas, r, "Puanı Yaz", bh * 0.36f, true)
        buttons.add(Btn(r) {
            tap()
            val over = match.endTurn()
            if (over) {
                screen = Screen.WINNER
                sounds?.play(Sounds.Fx.WIN)
                winT = 0f
                animateValue(1400, LinearInterpolator()) { winT = it }
            } else screen = Screen.READY
            updateBack()
        })
    }

    // ---------------- Kazanan ----------------

    private var winT = 1f

    private fun drawWinner(canvas: Canvas) {
        val cx = areaLeft + areaW / 2f
        val w = match.winner
        // Konfeti
        val n = 40
        for (i in 0 until n) {
            val sx = areaLeft + ((i * 73) % 100) / 100f * areaW
            val fall = ((winT + (i % 7) * 0.13f) % 1f)
            val sy = areaTop + fall * areaH
            paint.color = Palette.block(i % 8)
            val s = areaW * 0.018f
            canvas.save()
            canvas.rotate(i * 37f + winT * 360f, sx, sy)
            canvas.drawRect(sx - s, sy - s * 0.5f, sx + s, sy + s * 0.5f, paint)
            canvas.restore()
        }
        var y = areaTop + areaH * 0.2f
        drawTrophy(canvas, cx, y, areaW * 0.13f, Palette.gold)
        y += areaW * 0.28f
        textPaint.color = Palette.textSoft
        textPaint.textSize = areaW * 0.05f
        canvas.drawText("Kazanan", cx, y, textPaint)
        y += areaW * 0.12f
        textPaint.color = Palette.text
        textPaint.textSize = fitText(match.names[w], areaW * 0.85f, areaW * 0.11f)
        canvas.drawText(match.names[w], cx, y, textPaint)
        y += areaW * 0.1f
        drawScoreRow(canvas, y)
        val bh = areaW * 0.16f
        var by = areaTop + areaH - margin - bh * 2.3f
        val r1 = RectF(cx - areaW * 0.35f, by, cx + areaW * 0.35f, by + bh)
        pill(canvas, r1, "Rövanş", bh * 0.36f, true)
        buttons.add(Btn(r1) { tap(); match.newMatch(); screen = Screen.READY; updateBack() })
        by += bh * 1.3f
        val r2 = RectF(cx - areaW * 0.35f, by, cx + areaW * 0.35f, by + bh)
        pill(canvas, r2, "Ana Sayfa", bh * 0.36f, false)
        buttons.add(Btn(r2) { tap(); screen = Screen.HOME; updateBack() })
    }

    // =====================================================================
    // Paneller
    // =====================================================================

    private fun drawPanel(canvas: Canvas) {
        val save = canvas.saveLayerAlpha(null, (panelT * 255f).toInt().coerceIn(0, 255))
        paint.color = Palette.background
        paint.alpha = 235
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.alpha = 255
        when (panel) {
            Panel.THEMES -> drawThemesPanel(canvas)
            Panel.HELP -> drawHelpPanel(canvas)
            Panel.PAUSE -> drawPausePanel(canvas)
            Panel.NONE -> {}
        }
        canvas.restoreToCount(save)
    }

    private fun cardTopFor(ch: Float) = areaTop + (areaH - ch) / 2f + (1f - panelT) * areaH * 0.04f

    private fun drawPausePanel(canvas: Canvas) {
        val cw = areaW * 0.86f
        val bh = cw * 0.15f
        val ch = cw * 0.25f + bh * 3.6f
        val cx = areaLeft + areaW / 2f
        val top = cardTopFor(ch)
        drawCard(canvas, RectF(cx - cw / 2f, top, cx + cw / 2f, top + ch), cw * 0.07f)
        textPaint.color = Palette.text
        textPaint.textSize = cw * 0.08f
        canvas.drawText("Duraklatıldı", cx, top + cw * 0.14f, textPaint)
        var by = top + cw * 0.22f
        val l = cx - cw * 0.4f
        val r = cx + cw * 0.4f
        pillPanel(canvas, RectF(l, by, r, by + bh), "Devam Et", true) { tap(); hidePanel() }
        by += bh * 1.2f
        pillPanel(canvas, RectF(l, by, r, by + bh), "Turu Bitir", false) { tap(); hidePanel(); timeUp(); match.remainingMs = 0 }
        by += bh * 1.2f
        pillPanel(canvas, RectF(l, by, r, by + bh), "Ana Sayfa", false) {
            tap(); hidePanel(); screen = Screen.HOME; updateBack()
        }
    }

    private fun drawHelpPanel(canvas: Canvas) {
        val cw = areaW * 0.88f
        val cx = areaLeft + areaW / 2f
        textPaint.textSize = cw * 0.042f
        val items = listOf(
            "İki takıma ayrılın. Sırası gelen takımdan bir kişi anlatıcı olur.",
            "Anlatıcı karttaki kelimeyi, altındaki 5 yasak kelimeyi ve kelimenin kendisini söylemeden anlatır.",
            "Takım arkadaşları bilirse Doğru (+1). Yasak kelime söylenirse Yasak (−1). Zor gelirse Pas.",
            "Rakip takımdan biri ekranı izleyip yasak kelimeleri kontrol eder.",
            "Süre bitince puan yazılır, telefon diğer takıma geçer. Hedef puana ilk ulaşan takım kazanır."
        )
        val lines = items.map { wrap(it, cw * 0.78f) }
        val lh = textPaint.textSize * 1.4f
        val ch = cw * 0.2f + lines.sumOf { it.size } * lh + items.size * lh * 0.5f + cw * 0.22f
        val top = cardTopFor(ch)
        drawCard(canvas, RectF(cx - cw / 2f, top, cx + cw / 2f, top + ch), cw * 0.07f)
        textPaint.color = Palette.text
        textPaint.textSize = cw * 0.075f
        canvas.drawText("Nasıl Oynanır?", cx, top + cw * 0.13f, textPaint)
        var y = top + cw * 0.24f
        textPaint.textSize = cw * 0.042f
        for ((i, ls) in lines.withIndex()) {
            paint.color = Palette.block(i * 2)
            canvas.drawCircle(cx - cw * 0.42f + cw * 0.02f, y - textPaint.textSize * 0.35f, cw * 0.018f, paint)
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = Palette.text
            for (ln in ls) { canvas.drawText(ln, cx - cw * 0.36f, y, textPaint); y += lh }
            textPaint.textAlign = Paint.Align.CENTER
            y += lh * 0.5f
        }
        val bh = cw * 0.13f
        val by = top + ch - bh * 1.35f
        pillPanel(canvas, RectF(cx - cw * 0.25f, by, cx + cw * 0.25f, by + bh), "Anladım", true) { tap(); hidePanel() }
    }

    private fun drawThemesPanel(canvas: Canvas) {
        val themes = Themes.all
        val cw = areaW * 0.9f
        val pdg = cw * 0.06f
        val gap = cw * 0.035f
        val titleH = cw * 0.12f
        val btnH = cw * 0.13f
        val rows = (themes.size + 1) / 2
        val tileW = (cw - pdg * 2f - gap) / 2f
        val fixed = pdg + titleH + btnH + pdg + gap * 2f
        val tileH = min(tileW * 0.62f, (areaH * 0.95f - fixed) / rows - gap)
        val ch = fixed + rows * (tileH + gap)
        val cx = areaLeft + areaW / 2f
        val top = cardTopFor(ch)
        val left = cx - cw / 2f
        drawCard(canvas, RectF(left, top, left + cw, top + ch), cw * 0.07f)
        textPaint.color = Palette.text
        textPaint.textSize = cw * 0.072f
        canvas.drawText("Temalar", cx, top + pdg + titleH * 0.6f, textPaint)
        val tileTop = top + pdg + titleH
        for ((i, t) in themes.withIndex()) {
            val tl = left + pdg + (i % 2) * (tileW + gap)
            val tt = tileTop + (i / 2) * (tileH + gap)
            val r = RectF(tl, tt, tl + tileW, tt + tileH)
            val sel = t.id == Palette.theme.id
            paint.color = t.background
            canvas.drawRoundRect(r, tileW * 0.08f, tileW * 0.08f, paint)
            if (sel) {
                strokePaint.color = Palette.accent
                strokePaint.strokeWidth = tileW * 0.025f
                canvas.drawRoundRect(r, tileW * 0.08f, tileW * 0.08f, strokePaint)
            }
            val dr = tileH * 0.12f
            for (k in 0 until 4) {
                paint.color = Palette.blockOf(t, k * 2)
                canvas.drawCircle(r.left + tileW * 0.18f + k * dr * 2.6f, r.top + tileH * 0.38f, dr, paint)
            }
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = t.text
            textPaint.textSize = tileW * 0.09f
            canvas.drawText(t.name, r.left + tileW * 0.1f, r.top + tileH * 0.8f, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
            panelButtons.add(Btn(r) {
                tap()
                Palette.theme = t
                themeId = t.id
                prefs.edit().putString("pr_theme", t.id).apply()
                onThemeChanged?.invoke()
            })
        }
        val by = tileTop + rows * (tileH + gap) + gap
        pillPanel(canvas, RectF(cx - cw * 0.25f, by, cx + cw * 0.25f, by + btnH), "Tamam", true) { tap(); hidePanel() }
    }

    private fun showPanel(p: Panel) {
        panel = p
        panelAnim?.cancel()
        val from = panelT
        panelAnim = animateValue(200) { panelT = from + (1f - from) * it }
        updateBack()
        invalidate()
    }

    private fun hidePanel() {
        if (panel == Panel.NONE) return
        panelAnim?.cancel()
        val from = panelT
        panelAnim = animateValue(160, onEnd = { if (panelT <= 0f) panel = Panel.NONE; updateBack() }) { panelT = from * (1f - it) }
        lastTick = System.nanoTime()
    }

    /** Geri tuşu. */
    fun closePanel(): Boolean {
        if (panel != Panel.NONE) { hidePanel(); return true }
        return when (screen) {
            Screen.TURN -> { showPanel(Panel.PAUSE); true }
            Screen.SETUP, Screen.READY, Screen.WINNER -> { screen = Screen.HOME; updateBack(); invalidate(); true }
            Screen.SUMMARY -> true
            Screen.HOME -> false
        }
    }

    private fun updateBack() {
        onBackStateChanged?.invoke(panel != Panel.NONE || screen != Screen.HOME)
        invalidate()
    }

    // =====================================================================
    // Çizim yardımcıları
    // =====================================================================

    private fun drawCard(canvas: Canvas, r: RectF, radius: Float) {
        paint.color = Palette.shadow
        tmp.set(r.left, r.top + r.height() * 0.025f + 2f, r.right, r.bottom + r.height() * 0.025f + 2f)
        canvas.drawRoundRect(tmp, radius, radius, paint)
        paint.color = Palette.card
        canvas.drawRoundRect(r, radius, radius, paint)
    }

    private fun pill(canvas: Canvas, rect: RectF, label: String, size: Float, primary: Boolean) {
        val bh = rect.height()
        val base = if (primary) Palette.button else Palette.emptyCell
        paint.color = Palette.darker(base, 0.12f)
        tmp.set(rect.left, rect.top, rect.right, rect.bottom + bh * 0.08f)
        canvas.drawRoundRect(tmp, bh / 2f, bh / 2f, paint)
        paint.color = base
        canvas.drawRoundRect(rect, bh / 2f, bh / 2f, paint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = if (primary) Palette.darker(Palette.button, 0.68f) else Palette.text
        textPaint.textSize = fitText(label, rect.width() * 0.86f, size)
        canvas.drawText(label, rect.centerX(), rect.centerY() + textPaint.textSize * 0.36f, textPaint)
    }

    private fun pillPanel(canvas: Canvas, rect: RectF, label: String, primary: Boolean, action: () -> Unit) {
        pill(canvas, rect, label, rect.height() * 0.38f, primary)
        panelButtons.add(Btn(RectF(rect), action))
    }

    private fun fitText(text: String, maxW: Float, size: Float): Float {
        textPaint.textSize = size
        val w = textPaint.measureText(text)
        return if (w <= maxW || w <= 0f) size else size * maxW / w
    }

    private fun wrap(text: String, maxW: Float): List<String> {
        val out = ArrayList<String>()
        var cur = ""
        for (w in text.split(" ")) {
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (textPaint.measureText(t) <= maxW) cur = t else { if (cur.isNotEmpty()) out.add(cur); cur = w }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    private fun drawRoundButton(canvas: Canvas, r: RectF) {
        paint.color = Palette.emptyCell
        canvas.drawCircle(r.centerX(), r.centerY(), r.width() / 2f, paint)
    }

    private fun drawBackIcon(canvas: Canvas, r: RectF) {
        val s = r.width()
        strokePaint.color = Palette.text
        strokePaint.strokeWidth = s * 0.08f
        path.reset()
        path.moveTo(r.centerX() + s * 0.06f, r.centerY() - s * 0.17f)
        path.lineTo(r.centerX() - s * 0.11f, r.centerY())
        path.lineTo(r.centerX() + s * 0.06f, r.centerY() + s * 0.17f)
        canvas.drawPath(path, strokePaint)
    }

    private fun drawPauseIcon(canvas: Canvas, r: RectF) {
        val s = r.width()
        paint.color = Palette.text
        tmp.set(r.centerX() - s * 0.15f, r.centerY() - s * 0.17f, r.centerX() - s * 0.05f, r.centerY() + s * 0.17f)
        canvas.drawRoundRect(tmp, s * 0.03f, s * 0.03f, paint)
        tmp.set(r.centerX() + s * 0.05f, r.centerY() - s * 0.17f, r.centerX() + s * 0.15f, r.centerY() + s * 0.17f)
        canvas.drawRoundRect(tmp, s * 0.03f, s * 0.03f, paint)
    }

    private fun drawSoundIcon(canvas: Canvas, rect: RectF, on: Boolean) {
        val s = rect.width()
        val cx = rect.centerX() - s * 0.08f
        val cy = rect.centerY()
        paint.color = Palette.text
        path.reset()
        path.moveTo(cx - s * 0.2f, cy - s * 0.08f)
        path.lineTo(cx - s * 0.1f, cy - s * 0.08f)
        path.lineTo(cx + s * 0.04f, cy - s * 0.2f)
        path.lineTo(cx + s * 0.04f, cy + s * 0.2f)
        path.lineTo(cx - s * 0.1f, cy + s * 0.08f)
        path.lineTo(cx - s * 0.2f, cy + s * 0.08f)
        path.close()
        canvas.drawPath(path, paint)
        strokePaint.color = Palette.text
        strokePaint.strokeWidth = s * 0.06f
        if (on) {
            for (k in 1..2) {
                val rr = s * (0.1f + 0.1f * k)
                tmp.set(cx + s * 0.04f - rr, cy - rr, cx + s * 0.04f + rr, cy + rr)
                canvas.drawArc(tmp, -40f, 80f, false, strokePaint)
            }
        } else {
            val x0 = cx + s * 0.13f
            val d = s * 0.09f
            canvas.drawLine(x0, cy - d, x0 + d * 2f, cy + d, strokePaint)
            canvas.drawLine(x0, cy + d, x0 + d * 2f, cy - d, strokePaint)
        }
    }

    private fun drawThemeIcon(canvas: Canvas, rect: RectF) {
        val s = rect.width()
        val d = s * 0.13f
        val r = s * 0.11f
        val pos = arrayOf(floatArrayOf(-d, -d), floatArrayOf(d, -d), floatArrayOf(-d, d), floatArrayOf(d, d))
        val idx = intArrayOf(0, 4, 2, 5)
        for (k in 0 until 4) {
            paint.color = Palette.block(idx[k])
            canvas.drawCircle(rect.centerX() + pos[k][0], rect.centerY() + pos[k][1], r, paint)
        }
    }

    private fun drawCycleIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = r * 0.25f
        tmp.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(tmp, 20f, 280f, false, strokePaint)
        paint.color = color
        path.reset()
        val ax = cx + r * cos(PI / 9).toFloat()
        val ay = cy + r * sin(PI / 9).toFloat()
        path.moveTo(ax - r * 0.45f, ay - r * 0.1f)
        path.lineTo(ax + r * 0.45f, ay - r * 0.1f)
        path.lineTo(ax, ay + r * 0.5f)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawTrophy(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.color = color
        path.reset()
        path.moveTo(cx - r, cy - r)
        path.lineTo(cx + r, cy - r)
        path.quadTo(cx + r, cy + r * 0.6f, cx, cy + r * 0.7f)
        path.quadTo(cx - r, cy + r * 0.6f, cx - r, cy - r)
        path.close()
        canvas.drawPath(path, paint)
        strokePaint.color = color
        strokePaint.strokeWidth = r * 0.16f
        tmp.set(cx - r * 1.5f, cy - r * 0.8f, cx - r * 0.6f, cy + r * 0.1f)
        canvas.drawArc(tmp, 90f, 180f, false, strokePaint)
        tmp.set(cx + r * 0.6f, cy - r * 0.8f, cx + r * 1.5f, cy + r * 0.1f)
        canvas.drawArc(tmp, 270f, 180f, false, strokePaint)
        tmp.set(cx - r * 0.15f, cy + r * 0.6f, cx + r * 0.15f, cy + r * 1.1f)
        canvas.drawRect(tmp, paint)
        tmp.set(cx - r * 0.6f, cy + r * 1.05f, cx + r * 0.6f, cy + r * 1.35f)
        canvas.drawRoundRect(tmp, r * 0.1f, r * 0.1f, paint)
    }

    // =====================================================================
    // Dokunma
    // =====================================================================

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return true
        val x = event.x
        val y = event.y
        if (panel != Panel.NONE) {
            if (panelT >= 0.9f) for (b in panelButtons) if (hits(b.rect, x, y)) { performClick(); b.action(); invalidate(); break }
            return true
        }
        val showTop = screen != Screen.SUMMARY && screen != Screen.WINNER
        if (showTop) {
            if (hits(soundRect, x, y)) { performClick(); toggleSound(); return true }
            if (hits(themeRect, x, y)) { performClick(); tap(); showPanel(Panel.THEMES); return true }
            if (screen != Screen.HOME && hits(leftBtn, x, y)) {
                performClick(); tap()
                if (screen == Screen.TURN) showPanel(Panel.PAUSE) else { screen = Screen.HOME; updateBack() }
                return true
            }
        }
        for (b in buttons) if (b.rect.contains(x, y)) { performClick(); b.action(); invalidate(); return true }
        return true
    }

    private fun tap() = sounds?.play(Sounds.Fx.TAP)

    private fun toggleSound() {
        soundOn = !soundOn
        sounds?.enabled = soundOn
        prefs.edit().putBoolean("pr_sound", soundOn).apply()
        tap()
        invalidate()
    }

    private fun hits(r: RectF, x: Float, y: Float): Boolean {
        hit.set(r)
        hit.inset(-r.width() * 0.12f, -r.height() * 0.15f)
        return hit.contains(x, y)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun animateValue(
        duration: Long,
        interpolator: TimeInterpolator = DecelerateInterpolator(),
        onEnd: (() -> Unit)? = null,
        update: (Float) -> Unit
    ): ValueAnimator {
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = duration
        anim.interpolator = interpolator
        anim.addUpdateListener { update(it.animatedValue as Float); invalidate() }
        if (onEnd != null) anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) { onEnd(); invalidate() }
        })
        anim.start()
        return anim
    }
}
