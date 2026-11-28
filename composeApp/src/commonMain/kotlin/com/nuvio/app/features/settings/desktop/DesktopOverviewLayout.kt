package com.nuvio.app.features.settings.desktop

/**
 * What desktop Settings' Overview shows (design doc "Overview page"), as an ordered list of ids: a
 * section tile is `tile:<DesktopSettingsDestination name>` and a setting card is `card:<registry key>`
 * (the key of a `SettingsSearchEntry`, the one setting registry). Tiles always show above cards, each
 * kind in its own order. The list is saved per profile and syncs with the profile's settings.
 *
 * Ids the running app can't show (a page hidden by policy, a setting from a newer version) stay in the
 * list but are skipped when the board is drawn, so a device on an older build doesn't erase them.
 */
internal data class DesktopOverviewLayout(val ids: List<String>) {
    val tiles: List<String> get() = ids.filter { it.isOverviewTileId() }
    val cards: List<String> get() = ids.filter { it.isOverviewCardId() }

    operator fun contains(id: String): Boolean = id in ids

    /** Adds [id] at the end of its kind (tiles before cards), unless it's already there. */
    fun add(id: String): DesktopOverviewLayout {
        if (id in ids || !(id.isOverviewTileId() || id.isOverviewCardId())) return this
        return DesktopOverviewLayout(ids + id)
    }

    fun remove(id: String): DesktopOverviewLayout = DesktopOverviewLayout(ids - id)

    /**
     * Moves [id] to where [target] is, shifting the others (drag and drop onto [target]). Only within
     * one kind: a tile can't land among the cards.
     */
    fun moveOnto(id: String, target: String): DesktopOverviewLayout {
        if (id == target || id !in ids || target !in ids) return this
        if (id.isOverviewTileId() != target.isOverviewTileId()) return this
        val list = ids.toMutableList()
        val to = list.indexOf(target)
        list.remove(id)
        list.add(to, id)
        return DesktopOverviewLayout(list)
    }

    /**
     * Moves [id] one place within its kind ([step] -1 earlier, +1 later), skipping ids in [hidden]
     * that the board doesn't show. Option+↑/↓ and Option+←/→ in Edit.
     */
    fun step(id: String, step: Int, hidden: Set<String> = emptySet()): DesktopOverviewLayout {
        val sameKind = (if (id.isOverviewTileId()) tiles else cards).filter { it !in hidden }
        val at = sameKind.indexOf(id)
        if (at < 0) return this
        val neighbour = sameKind.getOrNull(at + step) ?: return this
        return moveOnto(id, neighbour)
    }

    companion object {
        /** New profiles (and Reset to default): five section tiles and six cards. */
        val Default = DesktopOverviewLayout(
            listOf(
                tileId(DesktopSettingsDestination.Profiles),
                tileId(DesktopSettingsDestination.Appearance),
                tileId(DesktopSettingsDestination.Downloads),
                tileId(DesktopSettingsDestination.About),
                tileId(DesktopSettingsDestination.Tracking),
                cardId(OverviewCardKeys.PreferredSubtitles),
                cardId(OverviewCardKeys.AutoPlayNext),
                cardId(OverviewCardKeys.SkipIntro),
                cardId(OverviewCardKeys.PosterHover),
                cardId(OverviewCardKeys.WeTrakrSync),
                cardId(OverviewCardKeys.PreferredAudio),
            ),
        )

        /** Reads a stored list: blanks and repeats dropped, order kept. */
        fun of(stored: List<String>?): DesktopOverviewLayout =
            if (stored == null) Default
            else DesktopOverviewLayout(stored.map(String::trim).filter { it.isOverviewTileId() || it.isOverviewCardId() }.distinct())
    }
}

/** Registry keys (`SettingsSearchEntry.key`) of the default cards. */
internal object OverviewCardKeys {
    const val PreferredSubtitles = "playback-preferred-subtitles"
    const val AutoPlayNext = "playback-auto-play-next"
    const val SkipIntro = "playback-skip-intro"
    const val PosterHover = "poster-hover-mode"
    const val WeTrakrSync = "wetrakr-sync-now"
    /** Stands in for the design's Play with card: desktop has no external player. */
    const val PreferredAudio = "playback-preferred-audio"
}

private const val TilePrefix = "tile:"
private const val CardPrefix = "card:"

internal fun tileId(destination: DesktopSettingsDestination): String = TilePrefix + destination.name
internal fun cardId(registryKey: String): String = CardPrefix + registryKey

internal fun String.isOverviewTileId(): Boolean = startsWith(TilePrefix) && length > TilePrefix.length
internal fun String.isOverviewCardId(): Boolean = startsWith(CardPrefix) && length > CardPrefix.length

/** The rail page a tile id stands for, or null when this build has no such page. */
internal fun String.overviewTileDestination(): DesktopSettingsDestination? =
    if (!isOverviewTileId()) null
    else DesktopSettingsDestination.entries.firstOrNull { it.name == removePrefix(TilePrefix) }

/** The registry key a card id stands for. */
internal fun String.overviewCardKey(): String? = if (isOverviewCardId()) removePrefix(CardPrefix) else null
