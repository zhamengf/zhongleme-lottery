package app.zhongjiangme.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryBet(
    val id: String,
    val time: Long,
    val game: String,
    val gameName: String,
    val issue: String,
    val date: String,
    val main: List<String>,
    val special: List<String>,
    val prizeName: String,
    val match: String,
    val prizeHint: String,
    val band: String,
    val extra: Boolean = false,
) {
    val won: Boolean get() = band.isNotBlank() && band != "none"
}

class HistoryStore(context: Context) {
    private val app = context.applicationContext
    private val file = File(app.filesDir, "lottery-history.json")

    fun all(): List<HistoryBet> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.toBet() }
        }.getOrDefault(emptyList())
    }

    fun purchases(): List<HistoryBet> = all()

    fun wins(): List<HistoryBet> = all().filter { it.won }

    fun add(items: List<HistoryBet>) {
        if (items.isEmpty()) return
        write((items + all()).take(400))
    }

    fun remove(id: String) {
        write(all().filterNot { it.id == id })
    }

    fun replaceAll(rows: List<HistoryBet>) {
        write(rows)
    }

    private fun write(rows: List<HistoryBet>) {
        val arr = JSONArray()
        rows.forEach { arr.put(it.toJson()) }
        file.writeText(arr.toString())
        DurableStore.syncAsync(app)
    }
}

private fun HistoryBet.toJson() = JSONObject()
    .put("id", id)
    .put("time", time)
    .put("game", game)
    .put("gameName", gameName)
    .put("issue", issue)
    .put("date", date)
    .put("main", JSONArray(main))
    .put("special", JSONArray(special))
    .put("prizeName", prizeName)
    .put("match", match)
    .put("prizeHint", prizeHint)
    .put("band", band)
    .put("extra", extra)

private fun JSONObject.toBet() = HistoryBet(
    id = optString("id"),
    time = optLong("time"),
    game = optString("game"),
    gameName = optString("gameName"),
    issue = optString("issue"),
    date = optString("date"),
    main = optJSONArray("main").toStrings(),
    special = optJSONArray("special").toStrings(),
    prizeName = optString("prizeName"),
    match = optString("match"),
    prizeHint = optString("prizeHint"),
    band = optString("band"),
    extra = optBoolean("extra"),
)

private fun JSONArray?.toStrings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it) }
}
