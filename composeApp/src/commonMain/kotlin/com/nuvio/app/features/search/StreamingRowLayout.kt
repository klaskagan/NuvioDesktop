package com.nuvio.app.features.search

import com.nuvio.app.features.home.HomeRowStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The rows of a tag page (a streaming service or any other discovery tag), in their default order.
 * [ServiceCollections] is a slot: it expands to the service's own rows (Marvel, Pixar…) and takes
 * no space on a page that has none, so one order works for every service.
 */
internal enum class StreamingRowId {
    Top10Shows, Top10Movies,
    OriginalsShows, OriginalsMovies,
    ServiceCollections,
    PopularShows, PopularMovies,
    TopRatedShows, TopRatedMovies,
    NewShows, NewMovies,
}

internal fun SearchShelfKey.rowId(): StreamingRowId = when (sort) {
    SearchShelfSort.Originals -> if (television) StreamingRowId.OriginalsShows else StreamingRowId.OriginalsMovies
    SearchShelfSort.Popular -> if (television) StreamingRowId.PopularShows else StreamingRowId.PopularMovies
    SearchShelfSort.TopRated -> if (television) StreamingRowId.TopRatedShows else StreamingRowId.TopRatedMovies
    SearchShelfSort.New -> if (television) StreamingRowId.NewShows else StreamingRowId.NewMovies
}

/** A combined movies-and-shows chart sits where the shows chart would. */
internal fun SearchTopTenCatalog.rowId(): StreamingRowId =
    if (television == false) StreamingRowId.Top10Movies else StreamingRowId.Top10Shows

/**
 * The user's row order, hidden rows and Row styles, shared by every tag page. [styles] holds the
 * styles that differ from a row's default ([defaultStyle]), by [StreamingRowId] name, or by
 * [collectionStyleKey] for one of a service's own rows.
 */
internal data class StreamingRowLayout(
    val order: List<StreamingRowId> = StreamingRowId.entries,
    val hidden: Set<StreamingRowId> = emptySet(),
    val styles: Map<String, String> = emptyMap(),
    /** Go3's rows (by [go3Key]): the order the user moved them into, and the ones hidden. */
    val go3Order: List<String> = emptyList(),
    val go3Hidden: Set<String> = emptySet(),
) {
    val visibleOrder: List<StreamingRowId> get() = order.filterNot(hidden::contains)

    fun styleOf(key: String): HomeRowStyle =
        styles[key]?.let(HomeRowStyle::fromId) ?: defaultStyle(key)

    fun withStyle(key: String, style: HomeRowStyle): StreamingRowLayout =
        copy(styles = if (style == defaultStyle(key)) styles - key else styles + (key to style.id))

    /**
     * [visible] is the rows a page showed, in their new order; they take back the same places in
     * [order] among themselves, so rows the page didn't show (hidden, or one this service lacks) stay put.
     */
    fun withVisibleOrder(visible: List<StreamingRowId>): StreamingRowLayout {
        val moved = visible.distinct().filter { it in order }
        if (moved.size < 2) return this
        val slots = moved.toHashSet()
        val queue = ArrayDeque(moved)
        return copy(order = order.map { if (it in slots) queue.removeFirst() else it })
    }

    fun moved(from: Int, to: Int): StreamingRowLayout {
        if (from == to || from !in order.indices || to !in order.indices) return this
        return copy(order = order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun withHidden(id: StreamingRowId, isHidden: Boolean): StreamingRowLayout =
        copy(hidden = if (isHidden) hidden + id else hidden - id)

    /**
     * Go3's rows in the user's order: rows the user moved take back their places among themselves,
     * in the saved order; rows never moved keep Go3's own place.
     */
    fun <T> arrangeGo3(rows: List<T>, keyOf: (T) -> String): List<T> {
        val saved = go3Order.withIndex().associate { it.value to it.index }
        val moved = rows.filter { keyOf(it) in saved }.sortedBy { saved.getValue(keyOf(it)) }
        if (moved.size < 2) return rows
        val queue = ArrayDeque(moved)
        return rows.map { if (keyOf(it) in saved) queue.removeFirst() else it }
    }

    /** [visible] is the Go3 rows a tab showed, in their new order; rows of other tabs keep theirs. */
    fun withGo3Order(visible: List<String>): StreamingRowLayout {
        val shown = visible.distinct()
        return copy(go3Order = (shown + go3Order.filterNot(shown::contains)).take(MAX_GO3_ROWS))
    }

    fun withGo3Hidden(key: String, isHidden: Boolean): StreamingRowLayout =
        copy(go3Hidden = if (isHidden) go3Hidden + key else go3Hidden - key)

    fun encode(): String = json.encodeToString(
        Stored.serializer(),
        Stored(order.map { it.name }, hidden.map { it.name }, styles, go3Order, go3Hidden.toList()),
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** A service's own row (Marvel, Pixar…): it has a style of its own, kept by its catalog key. */
        fun collectionStyleKey(sectionKey: String): String = "collection:$sectionKey"

        /** A Go3 row's key for order, hiding and its Row style. */
        fun go3Key(rowId: Long): String = "go3:$rowId"

        private const val MAX_GO3_ROWS = 400

        /** Top 10 shows as Numbered ranking (Large, as before row styles); every other row as Automatic. */
        fun defaultStyle(key: String): HomeRowStyle = when (key) {
            StreamingRowId.Top10Shows.name, StreamingRowId.Top10Movies.name -> HomeRowStyle.NumberedRanking
            else -> HomeRowStyle.Automatic
        }

        @Serializable
        private data class Stored(
            val order: List<String> = emptyList(),
            val hidden: List<String> = emptyList(),
            val styles: Map<String, String> = emptyMap(),
            val go3Order: List<String> = emptyList(),
            val go3Hidden: List<String> = emptyList(),
        )

        /**
         * Ids this build doesn't know are dropped; rows added since the layout was saved are
         * inserted after the row that precedes them by default, so they never go missing.
         */
        fun decode(payload: String?): StreamingRowLayout {
            val stored = payload?.takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString(Stored.serializer(), it) }.getOrNull() }
                ?: return StreamingRowLayout()
            val byName = StreamingRowId.entries.associateBy { it.name }
            val order = stored.order.mapNotNull(byName::get).distinct().toMutableList()
            StreamingRowId.entries.forEachIndexed { index, id ->
                if (id in order) return@forEachIndexed
                val previous = StreamingRowId.entries.take(index).lastOrNull { it in order }
                order.add(if (previous == null) 0 else order.indexOf(previous) + 1, id)
            }
            return StreamingRowLayout(
                order, stored.hidden.mapNotNull(byName::get).toSet(), stored.styles,
                stored.go3Order.distinct(), stored.go3Hidden.toSet(),
            )
        }
    }
}

/** Profile-scoped, device-local row layout. */
internal object StreamingRowLayoutRepository {
    private val _layout = MutableStateFlow(StreamingRowLayout())
    val layout: StateFlow<StreamingRowLayout> = _layout.asStateFlow()
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _layout.value = StreamingRowLayout.decode(SearchPreferencesStorage.loadTagRowLayout())
    }

    fun onProfileChanged() {
        loaded = false
        ensureLoaded()
    }

    fun moveByIndex(from: Int, to: Int) = update { it.moved(from, to) }

    fun setHidden(id: StreamingRowId, hidden: Boolean) = update { it.withHidden(id, hidden) }

    fun setStyle(key: String, style: HomeRowStyle) = update { it.withStyle(key, style) }

    fun applyVisibleOrder(visible: List<StreamingRowId>) = update { it.withVisibleOrder(visible) }

    fun applyGo3Order(visible: List<String>) = update { it.withGo3Order(visible) }

    fun setGo3Hidden(key: String, hidden: Boolean) = update { it.withGo3Hidden(key, hidden) }

    fun reset() = update { StreamingRowLayout() }

    private fun update(change: (StreamingRowLayout) -> StreamingRowLayout) {
        ensureLoaded()
        val next = change(_layout.value)
        if (next == _layout.value) return
        _layout.value = next
        SearchPreferencesStorage.saveTagRowLayout(next.encode())
    }
}
