package app.zhongjiangme.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HeldTicket(
    val ticket: Ticket,
    val times: Int = 1,
    val hold: Boolean = false,
    val game: String = "ssq",
    val extra: Boolean = false,
) {
    val key: String get() = "$game:${ticket.key}"
}

data class GamePickPref(
    val count: String = "5",
    val mode: String = "fixed",
    val mainFixed: Set<Int> = emptySet(),
    val mainEx: Set<Int> = emptySet(),
    val spFixed: Set<Int> = emptySet(),
    val spEx: Set<Int> = emptySet(),
    val oddMin: String = "",
    val oddMax: String = "",
    val bigMin: String = "",
    val bigMax: String = "",
    val sumMin: String = "",
    val sumMax: String = "",
    val repMin: String = "",
    val repMax: String = "",
    val consecutive: String = "any",
    val strategy: String = "random",
    val window: String = "100",
    val avoid: Boolean = false,
    val holdTimes: String = "1",
)

class PickStore(context: Context) {
    private val app = context.applicationContext
    private val file = File(app.filesDir, "lottery-picks.json")

    fun loadPref(game: String): GamePickPref {
        val obj = read().optJSONObject("prefs")?.optJSONObject(game) ?: return GamePickPref()
        return obj.toPref()
    }

    fun savePref(game: String, pref: GamePickPref) {
        val root = read()
        val prefs = root.optJSONObject("prefs") ?: JSONObject()
        prefs.put(game, pref.toJson())
        root.put("prefs", prefs)
        file.writeText(root.toString())
        DurableStore.syncAsync(app)
    }

    fun load(game: String): List<HeldTicket> = loadAll().filter { it.game == game }

    fun loadAll(): List<HeldTicket> {
        val root = read()
        val mixed = root.optJSONArray("all")
        if (mixed != null) {
            return (0 until mixed.length()).mapNotNull { i -> mixed.optJSONObject(i)?.toHeld() }
        }
        val out = mutableListOf<HeldTicket>()
        listOf("ssq", "dlt").forEach { game ->
            val arr = root.optJSONArray(game) ?: return@forEach
            (0 until arr.length()).mapNotNullTo(out) { i -> arr.optJSONObject(i)?.toHeld(game) }
        }
        return out
    }

    fun save(game: String, items: List<HeldTicket>) {
        saveAll(loadAll().filterNot { it.game == game } + items.map { it.copy(game = game) })
    }

    fun saveAll(items: List<HeldTicket>) {
        val root = read()
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        root.put("all", arr)
        file.writeText(root.toString())
        DurableStore.syncAsync(app)
    }

    private fun read(): JSONObject {
        if (!file.exists()) return JSONObject()
        return runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
    }
}

private fun HeldTicket.toJson() = JSONObject()
    .put("main", JSONArray(ticket.main))
    .put("special", JSONArray(ticket.special))
    .put("sum", ticket.sum)
    .put("odd", ticket.odd)
    .put("big", ticket.big)
    .put("algo", ticket.algoName)
    .put("reason", ticket.reason)
    .put("times", times)
    .put("hold", hold)
    .put("game", game)
    .put("extra", extra)
    .also { if (ticket.confidence != null) it.put("confidence", ticket.confidence) }

private fun JSONObject.toHeld(fallbackGame: String = "ssq"): HeldTicket {
    val ticket = Ticket(
        main = optJSONArray("main").strings(),
        special = optJSONArray("special").strings(),
        sum = optInt("sum"),
        odd = optInt("odd"),
        big = optInt("big"),
        confidence = if (has("confidence") && !isNull("confidence")) optDouble("confidence") else null,
        algoName = optString("algo"),
        reason = optString("reason"),
    )
    val game = optString("game").ifBlank { fallbackGame }
    return HeldTicket(ticket, optInt("times", 1).coerceIn(1, 99), optBoolean("hold"), game, optBoolean("extra"))
}

private fun GamePickPref.toJson() = JSONObject()
    .put("count", count)
    .put("mode", mode)
    .put("main_fixed", JSONArray(mainFixed.toList()))
    .put("main_ex", JSONArray(mainEx.toList()))
    .put("sp_fixed", JSONArray(spFixed.toList()))
    .put("sp_ex", JSONArray(spEx.toList()))
    .put("odd_min", oddMin)
    .put("odd_max", oddMax)
    .put("big_min", bigMin)
    .put("big_max", bigMax)
    .put("sum_min", sumMin)
    .put("sum_max", sumMax)
    .put("rep_min", repMin)
    .put("rep_max", repMax)
    .put("consecutive", consecutive)
    .put("strategy", strategy)
    .put("window", window)
    .put("avoid", avoid)
    .put("hold_times", holdTimes)

private fun JSONObject.toPref() = GamePickPref(
    count = optString("count", "5").ifBlank { "5" },
    mode = optString("mode", "fixed").ifBlank { "fixed" },
    mainFixed = optJSONArray("main_fixed").ints(),
    mainEx = optJSONArray("main_ex").ints(),
    spFixed = optJSONArray("sp_fixed").ints(),
    spEx = optJSONArray("sp_ex").ints(),
    oddMin = optString("odd_min"),
    oddMax = optString("odd_max"),
    bigMin = optString("big_min"),
    bigMax = optString("big_max"),
    sumMin = optString("sum_min"),
    sumMax = optString("sum_max"),
    repMin = optString("rep_min"),
    repMax = optString("rep_max"),
    consecutive = optString("consecutive", "any").ifBlank { "any" },
    strategy = optString("strategy", "random").ifBlank { "random" },
    window = optString("window", "100").ifBlank { "100" },
    avoid = optBoolean("avoid"),
    holdTimes = optString("hold_times", "1").ifBlank { "1" },
)

private fun JSONArray?.ints(): Set<Int> {
    if (this == null) return emptySet()
    return (0 until length()).map { optInt(it) }.toSet()
}

private fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it) }
}

fun ticketFromNumbers(main: List<Int>, special: List<Int>, bigLine: Int): Ticket {
    val mainText = main.sorted().map { "%02d".format(it) }
    val specialText = special.sorted().map { "%02d".format(it) }
    return Ticket(
        main = mainText,
        special = specialText,
        sum = main.sum(),
        odd = main.count { it % 2 == 1 },
        big = main.count { it >= bigLine },
        confidence = null,
        algoName = "",
        reason = "",
    )
}
