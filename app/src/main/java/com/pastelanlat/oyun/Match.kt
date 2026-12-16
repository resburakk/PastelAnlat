package com.pastelanlat.oyun

import android.content.Context
import android.content.SharedPreferences

/** Bir kart: anlatılacak kelime ve söylenmesi yasak 5 kelime. */
class Card(val word: String, val banned: List<String>)

/** Kart destesi: kartlar karışık sırayla gelir, bitene kadar tekrar etmez (oyunlar arası da). */
class Deck(context: Context, private val prefs: SharedPreferences) {
    val cards: List<Card> = context.assets.open("kartlar.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
        lines.map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { ln ->
            val p = ln.split("|").map { it.trim() }
            if (p.size >= 6) Card(p[0], p.subList(1, 6)) else null
        }.toList()
    }
    private var order = IntArray(0)
    private var pos = 0

    init {
        val saved = prefs.getString("d_order", null)
        val arr = saved?.split(",")?.mapNotNull { it.toIntOrNull() }?.toIntArray()
        if (arr != null && arr.size == cards.size) {
            order = arr
            pos = prefs.getInt("d_pos", 0)
        } else reshuffle()
    }

    private fun reshuffle() {
        order = IntArray(cards.size) { it }
        val r = java.util.Random()
        for (i in order.size - 1 downTo 1) {
            val j = r.nextInt(i + 1)
            val t = order[i]; order[i] = order[j]; order[j] = t
        }
        pos = 0
        save()
    }

    fun next(): Int {
        if (pos >= order.size) reshuffle()
        val c = order[pos++]
        prefs.edit().putInt("d_pos", pos).apply()
        return c
    }

    private fun save() {
        prefs.edit().putString("d_order", order.joinToString(",")).putInt("d_pos", pos).apply()
    }
}

/** Takım adı seçenekleri (dokununca sıradaki gelir). */
object Names {
    val all = listOf(
        "Pembe Takım", "Mavi Takım", "Simitler", "Martılar", "Lokumlar", "Baklavalar",
        "Çaycılar", "Kediler", "Laleler", "Fındıklar", "Yıldızlar", "Bulutlar",
        "Kızlar", "Erkekler", "Gençler", "Büyükler"
    )
}

/** Tur içinde bir kartın sonucu. */
enum class Result { DOGRU, YASAK, PAS }

/** Maç durumu: ayarlar, takımlar, skorlar ve sıra. */
class Match(private val prefs: SharedPreferences) {
    var active = false
    val names = arrayOf(Names.all[0], Names.all[1])
    val scores = IntArray(2)
    val turnsPlayed = IntArray(2)
    var team = 0
    var seconds = 60
    var passes = 3            // -1 = sınırsız
    var target = 30

    // Anlık tur
    var remainingMs = 0L
    var passesLeft = 0
    var current = -1
    val turnCards = ArrayList<Pair<Int, Result>>()

    init { load() }

    fun newMatch() {
        active = true
        scores[0] = 0; scores[1] = 0
        turnsPlayed[0] = 0; turnsPlayed[1] = 0
        team = 0
        turnCards.clear()
        current = -1
        save()
    }

    fun startTurn(deck: Deck) {
        remainingMs = seconds * 1000L
        passesLeft = passes
        turnCards.clear()
        current = deck.next()
    }

    fun answer(r: Result, deck: Deck): Boolean {
        if (current < 0) return false
        if (r == Result.PAS) {
            if (passesLeft == 0) return false
            if (passesLeft > 0) passesLeft--
        }
        turnCards.add(current to r)
        current = deck.next()
        return true
    }

    val turnCorrect get() = turnCards.count { it.second == Result.DOGRU }
    val turnBanned get() = turnCards.count { it.second == Result.YASAK }
    val turnPoints get() = turnCorrect - turnBanned

    /** Tur bitince puanı yazar, sırayı değiştirir. Maç bittiyse true. */
    fun endTurn(): Boolean {
        scores[team] += turnPoints
        turnsPlayed[team]++
        current = -1
        team = 1 - team
        val over = turnsPlayed[0] == turnsPlayed[1] && maxOf(scores[0], scores[1]) >= target && scores[0] != scores[1]
        if (over) active = false
        save()
        return over
    }

    val winner get() = if (scores[0] >= scores[1]) 0 else 1

    fun save() {
        prefs.edit()
            .putBoolean("m_active", active)
            .putString("m_names", names.joinToString("|"))
            .putString("m_scores", "${scores[0]},${scores[1]},${turnsPlayed[0]},${turnsPlayed[1]}")
            .putInt("m_team", team)
            .putInt("m_seconds", seconds)
            .putInt("m_passes", passes)
            .putInt("m_target", target)
            .apply()
    }

    private fun load() {
        active = prefs.getBoolean("m_active", false)
        prefs.getString("m_names", null)?.split("|")?.let { if (it.size == 2) { names[0] = it[0]; names[1] = it[1] } }
        prefs.getString("m_scores", null)?.split(",")?.mapNotNull { it.toIntOrNull() }?.let {
            if (it.size == 4) { scores[0] = it[0]; scores[1] = it[1]; turnsPlayed[0] = it[2]; turnsPlayed[1] = it[3] }
        }
        team = prefs.getInt("m_team", 0).coerceIn(0, 1)
        seconds = prefs.getInt("m_seconds", 60)
        passes = prefs.getInt("m_passes", 3)
        target = prefs.getInt("m_target", 30)
    }
}
