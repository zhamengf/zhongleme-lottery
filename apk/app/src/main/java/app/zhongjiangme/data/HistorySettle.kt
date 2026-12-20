package app.zhongjiangme.data

object HistorySettle {
    fun run(api: LotteryApi, store: HistoryStore) {
        val rows = store.all()
        var changed = false
        val next = rows.map { row ->
            if (row.band.isNotBlank() || row.issue.isBlank()) return@map row
            val query = runCatching { api.query(row.game, row.issue, "") }.getOrNull() ?: return@map row
            if (query.status != "found") return@map row
            val main = row.main.mapNotNull { it.toIntOrNull() }
            val special = row.special.mapNotNull { it.toIntOrNull() }
            val prize = runCatching { api.prize(row.game, main, special, row.issue, row.date) }.getOrNull()
                ?: return@map row
            changed = true
            row.copy(
                date = prize.draw.date.ifBlank { query.detail?.date ?: row.date },
                prizeName = prize.name,
                match = prize.match,
                prizeHint = prize.prizeHint,
                band = prize.band.ifBlank { "none" },
            )
        }
        if (changed) store.replaceAll(next)
    }
}
