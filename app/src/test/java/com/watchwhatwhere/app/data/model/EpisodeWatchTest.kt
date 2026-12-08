package com.watchwhatwhere.app.data.model

import com.watchwhatwhere.app.data.testJson
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F6: the Watch episodes model (a port of the website's episodeWatchModel), links and badges. */
class EpisodeWatchTest {

    private fun title(json: String): TitleDetail = testJson.decodeFromString(TitleDetail.serializer(), json)

    private fun modelOf(json: String): EpisodeWatchModel? {
        val detail = title(json)
        return EpisodeWatch.model(detail.episodewatch, detail.episodes)
    }

    /** /jsonc/title/8627357 (True Justice), trimmed to two episodes and their links. */
    private val trueJustice = """
        {"id": 8627357, "typa": "tvSeries", "nama": "True Justice",
         "episodes": [
           {"episodeid": 1443950, "seasonnum": 2, "episodenum": 4, "name": "All In", "id": 1443950,
            "episodeinfo": {"id": 1443950, "nama": "All In", "startYear": "2012", "wu": []}},
           {"episodeid": 1668068, "seasonnum": 2, "episodenum": 1, "name": "Vengeance is Mine", "id": 1668068,
            "episodeinfo": {"id": 1668068, "nama": "Vengeance is Mine", "startYear": "2012", "wu": ["free", "plus"]}}
         ],
         "episodewatch": [
           {"episodeid": 1668068, "id": 5214970, "source": "appletvPrimeVideo", "viewcost": "plus",
            "logo": "https://watchwhatwhere.com/img/static/2435d86d9827b49df45e7ecce6fcdf33.png", "provider": "Prime Video on Apple Tv"},
           {"episodeid": 1668068, "id": 5223278, "source": "plexfree", "viewcost": "free",
            "logo": "https://watchwhatwhere.com/cachedimages/c0/96/c0960c866ae72e3b67f800fb3298294b.jpg", "provider": "Plex"},
           {"episodeid": 1443950, "id": 5223100, "source": "plexfree", "viewcost": "free",
            "logo": "https://watchwhatwhere.com/cachedimages/c0/96/c0960c866ae72e3b67f800fb3298294b.jpg", "provider": "Plex"}
         ]}
    """.trimIndent()

    // ── ewId / ewNum / labels ──────────────────────────────────────────────

    @Test
    fun idsAreWholeNumbersOrDigitStrings() {
        assertEquals("1668068", EpisodeWatch.ewId(JsonPrimitive(1668068)))
        assertEquals("1668068", EpisodeWatch.ewId(JsonPrimitive("1668068")))
        assertEquals("0001", EpisodeWatch.ewId(JsonPrimitive("0001")))
        assertEquals("2", EpisodeWatch.ewId(JsonPrimitive(2.0)))
        assertEquals("999999999999999", EpisodeWatch.ewId(JsonPrimitive(999_999_999_999_999L)))
        assertEquals("999999999999999999", EpisodeWatch.ewId(JsonPrimitive("999999999999999999")))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive(1_000_000_000_000_000L)))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive("1234567890123456789")))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive("000")))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive(0)))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive(-4)))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive(1.5)))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive(" 12")))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive("12a")))
        assertEquals("", EpisodeWatch.ewId(JsonPrimitive(true)))
        assertEquals("", EpisodeWatch.ewId(JsonNull))
        assertEquals("", EpisodeWatch.ewId(null as kotlinx.serialization.json.JsonElement?))
        assertEquals("12", EpisodeWatch.ewId(12L))
        assertEquals("", EpisodeWatch.ewId(0L))
        assertEquals("", EpisodeWatch.ewId(null as Long?))
    }

    @Test
    fun numbersAreSmallWholeNumbers() {
        assertEquals(3, EpisodeWatch.ewNum(JsonPrimitive(3)))
        assertEquals(7, EpisodeWatch.ewNum(JsonPrimitive("07")))
        assertEquals(2012, EpisodeWatch.ewNum(JsonPrimitive("2012")))
        assertEquals(0, EpisodeWatch.ewNum(JsonPrimitive("0")))
        assertEquals(0, EpisodeWatch.ewNum(JsonPrimitive(0)))
        assertEquals(0, EpisodeWatch.ewNum(JsonPrimitive(-1)))
        assertEquals(0, EpisodeWatch.ewNum(JsonPrimitive(1_000_000_000)))
        assertEquals(999_999_999, EpisodeWatch.ewNum(JsonPrimitive(999_999_999)))
        assertEquals(0, EpisodeWatch.ewNum(JsonPrimitive("1234567890")))
        assertEquals(0, EpisodeWatch.ewNum(JsonPrimitive(2.5)))
        assertEquals(0, EpisodeWatch.ewNum(JsonNull))
        assertEquals(4, EpisodeWatch.ewNum(4))
        assertEquals(0, EpisodeWatch.ewNum(null as Int?))
    }

    @Test
    fun labelsNameSeasonsAndSpecials() {
        assertEquals("S2E4", EpisodeWatch.label(2, 4))
        assertEquals("S2", EpisodeWatch.label(2, 0))
        assertEquals("Specials E3", EpisodeWatch.label(0, 3))
        assertEquals("Specials", EpisodeWatch.label(0, 0))
    }

    // ── The model ─────────────────────────────────────────────────────────

    @Test
    fun aSeriesGetsOneTilePerServiceAndCost() {
        val model = modelOf(trueJustice)!!
        assertFalse(model.single)
        // Free first, then the add-on.
        assertEquals(listOf("plexfree", "appletvPrimeVideo"), model.tiles.map { it.source })
        val plex = model.tiles[0]
        assertEquals("free", plex.viewcost)
        assertEquals("Plex", plex.provider)
        assertEquals(0, plex.rank)
        // Episode order within the season: E1 before E4.
        assertEquals(
            listOf(
                EpisodeWatchRow(episodeId = 1668068, wid = 5223278, label = "S2E1", name = "Vengeance is Mine"),
                EpisodeWatchRow(episodeId = 1443950, wid = 5223100, label = "S2E4", name = "All In")
            ),
            plex.rows
        )
        assertEquals(4, model.tiles[1].rank)
        assertEquals("Prime Video on Apple Tv", model.tiles[1].provider)
        assertEquals(
            "https://watchwhatwhere.com/cachedimagessmall/c0/96/c0960c866ae72e3b67f800fb3298294b.jpg",
            plex.logoUrl
        )
    }

    @Test
    fun entriesThatCantBeShownAreLeftOut() {
        val model = modelOf(
            """{"id": 1, "typa": "tvSeries", "nama": "S",
                "episodes": [{"episodeid": 10, "seasonnum": 1, "episodenum": 1, "name": "A"}],
                "episodewatch": [
                  {"episodeid": 999, "id": 1, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 10, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 10, "id": 0, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 10, "id": 2, "source": "", "viewcost": "free"},
                  {"episodeid": 10, "id": 3, "source": 7, "viewcost": "free"},
                  "not an object",
                  {"episodeid": "abc", "id": 4, "source": "tubi", "viewcost": "free"},
                  {"episodeid": "10", "id": "5", "source": "tubi", "viewcost": "FREE"}
                ]}"""
        )!!
        assertTrue(model.single)
        assertEquals(1, model.tiles.size)
        assertEquals("tubi", model.tiles[0].source)
        assertEquals("free", model.tiles[0].viewcost)
        // No provider name: the source; no logo: "".
        assertEquals("tubi", model.tiles[0].provider)
        assertEquals("", model.tiles[0].logo)
        assertNull(model.tiles[0].logoUrl)
        assertEquals(listOf(EpisodeWatchRow(10, 5, "S1E1", "A")), model.tiles[0].rows)
    }

    @Test
    fun noUsableEntryMeansNoSection() {
        val episodes = """[{"episodeid": 10, "seasonnum": 1, "episodenum": 1}]"""
        assertNull(modelOf("""{"id": 1, "typa": "tvSeries", "nama": "S", "episodes": $episodes}"""))
        assertNull(modelOf("""{"id": 1, "typa": "tvSeries", "nama": "S", "episodes": $episodes, "episodewatch": []}"""))
        assertNull(modelOf("""{"id": 1, "typa": "tvSeries", "nama": "S", "episodes": $episodes, "episodewatch": {}}"""))
        assertNull(
            modelOf(
                """{"id": 1, "typa": "tvSeries", "nama": "S", "episodes": [],
                    "episodewatch": [{"episodeid": 10, "id": 1, "source": "tubi", "viewcost": "free"}]}"""
            )
        )
    }

    @Test
    fun anEpisodeIsListedOnceInATileAndTheFirstEntryWins() {
        val model = modelOf(
            """{"id": 1, "typa": "tvSeries", "nama": "S",
                "episodes": [{"episodeid": 10, "seasonnum": 1, "episodenum": 1, "name": "A"},
                             {"episodeid": 10, "seasonnum": 9, "episodenum": 9, "name": "Later copy"}],
                "episodewatch": [
                  {"episodeid": 10, "id": 1, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 10, "id": 2, "source": "tubi", "viewcost": "free", "provider": "Tubi TV", "logo": "https://x/l.png"}
                ]}"""
        )!!
        val tile = model.tiles.single()
        assertEquals(listOf(EpisodeWatchRow(10, 1, "S1E1", "A")), tile.rows)
        // The tile still takes the first provider name and logo it finds.
        assertEquals("Tubi TV", tile.provider)
        assertEquals("https://x/l.png", tile.logo)
    }

    @Test
    fun rowsGoBySeasonSpecialsLastThenEpisodeYearAndId() {
        val model = modelOf(
            """{"id": 1, "typa": "tvSeries", "nama": "S",
                "episodes": [
                  {"episodeid": 1, "seasonnum": 0, "episodenum": 3, "name": "Special"},
                  {"episodeid": 2, "seasonnum": 2, "episodenum": 0, "name": "Two, no number"},
                  {"episodeid": 3, "seasonnum": 2, "episodenum": 1, "name": "Two one"},
                  {"episodeid": 4, "seasonnum": 1, "episodenum": 5, "name": "One five"},
                  {"episodeid": 6, "seasonnum": 0, "episodenum": 0, "name": "", "episodeinfo": {"startYear": "2001"}},
                  {"episodeid": 5, "seasonnum": 0, "episodenum": 0, "name": "", "episodeinfo": {"startYear": 1999}},
                  {"episodeid": 7, "seasonnum": 0, "episodenum": 0, "name": ""}
                ],
                "episodewatch": [
                  {"episodeid": 1, "id": 11, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 2, "id": 12, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 3, "id": 13, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 4, "id": 14, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 7, "id": 17, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 6, "id": 16, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 5, "id": 15, "source": "tubi", "viewcost": "free"}
                ]}"""
        )!!
        val rows = model.tiles.single().rows
        assertEquals(listOf(4L, 3L, 2L, 1L, 5L, 6L, 7L), rows.map { it.episodeId })
        assertEquals(listOf("S1E5", "S2E1", "S2", "Specials E3", "Specials", "Specials", "Specials"), rows.map { it.label })
    }

    @Test
    fun tilesGoByCostThenMoreEpisodesThenSourceAndCost() {
        val model = modelOf(
            """{"id": 1, "typa": "tvSeries", "nama": "S",
                "episodes": [{"episodeid": 1, "seasonnum": 1, "episodenum": 1},
                             {"episodeid": 2, "seasonnum": 1, "episodenum": 2}],
                "episodewatch": [
                  {"episodeid": 1, "id": 1, "source": "vudu", "viewcost": "buy"},
                  {"episodeid": 1, "id": 2, "source": "odd", "viewcost": "weird"},
                  {"episodeid": 1, "id": 3, "source": "zeta", "viewcost": "free"},
                  {"episodeid": 1, "id": 4, "source": "alpha", "viewcost": "free"},
                  {"episodeid": 1, "id": 5, "source": "pluto", "viewcost": "free"},
                  {"episodeid": 2, "id": 6, "source": "pluto", "viewcost": "free"},
                  {"episodeid": 1, "id": 7, "source": "roku", "viewcost": "ads"},
                  {"episodeid": 1, "id": 8, "source": "vudu", "viewcost": "rent"},
                  {"episodeid": 1, "id": 9, "source": "netflix", "viewcost": "sub"},
                  {"episodeid": 1, "id": 10, "source": "max", "viewcost": "subscription"},
                  {"episodeid": 1, "id": 11, "source": "amc", "viewcost": "plus"},
                  {"episodeid": 1, "id": 12, "source": "nocost"}
                ]}"""
        )!!
        assertEquals(
            listOf(
                "pluto/free", "alpha/free", "zeta/free", "roku/ads", "netflix/sub", "max/subscription",
                "amc/plus", "vudu/rent", "vudu/buy", "nocost/", "odd/weird"
            ),
            model.tiles.map { "${it.source}/${it.viewcost}" }
        )
        assertEquals(999, model.tiles.last().rank)
    }

    @Test
    fun theUsersPreferencesOrderTheTiles() {
        val model = modelOf(
            """{"id": 1, "typa": "tvSeries", "nama": "S",
                "episodes": [{"episodeid": 1, "seasonnum": 1, "episodenum": 1}],
                "episodewatch": [
                  {"episodeid": 1, "id": 1, "source": "a", "viewcost": "free"},
                  {"episodeid": 1, "id": 2, "source": "b", "viewcost": "sub"},
                  {"episodeid": 1, "id": 3, "source": "c", "viewcost": "rent"},
                  {"episodeid": 1, "id": 4, "source": "d", "viewcost": "buy"}
                ]}"""
        )!!
        assertEquals(listOf("a", "b", "c", "d"), EpisodeWatch.ordered(model.tiles, emptyMap()).map { it.source })
        assertEquals(
            listOf("c", "b", "d", "a"),
            EpisodeWatch.ordered(model.tiles, mapOf("a" to "hide", "c" to "prio", "x" to "prio")).map { it.source }
        )
        // Hidden tiles stay (dimmed); "show" counts as no preference.
        assertEquals(
            listOf("b", "a", "c", "d"),
            EpisodeWatch.ordered(model.tiles, mapOf("b" to "prio", "a" to "show")).map { it.source }
        )
    }

    @Test
    fun theOpenSheetFollowsItsTileAndClosesWhenItIsGone() {
        val tiles = modelOf(trueJustice)!!.tiles
        val plex = tiles.first { it.source == "plexfree" }
        val prime = tiles.first { it.source == "appletvPrimeVideo" }
        assertEquals(prime, EpisodeWatch.tileOf(tiles, prime.key))
        // In the user's order too (the key, not the place, says which sheet is open).
        assertEquals(prime, EpisodeWatch.tileOf(EpisodeWatch.ordered(tiles, mapOf("appletvPrimeVideo" to "prio")), prime.key))
        assertNull(EpisodeWatch.tileOf(tiles, null))
        // The same service at another cost is another tile.
        assertNull(EpisodeWatch.tileOf(tiles, plex.copy(viewcost = "ads").key))
        // Gone after the page was refreshed: no sheet.
        assertNull(EpisodeWatch.tileOf(listOf(plex), prime.key))
        assertNull(EpisodeWatch.tileOf(emptyList(), plex.key))
    }

    // ── Links, badges, texts ──────────────────────────────────────────────

    @Test
    fun anEpisodeOpensThroughTheSitesWatchLink() {
        assertEquals(
            "https://watchwhatwhere.com/watch/eyJpZCI6MTY2ODA2OCwid2lkIjo1MjIzMjc4fQ==",
            EpisodeWatch.watchUrl(1668068, 5223278)
        )
        assertEquals(
            "https://watchwhatwhere.com/watch/eyJpZCI6MTY2ODA2OCwid2lkIjo1MjIzMjc4fQ==",
            EpisodeWatchRow(1668068, 5223278, "S2E1", "Vengeance is Mine").watchUrl
        )
    }

    @Test
    fun onlyAFreeLinkGivesTheFreeBadge() {
        val detail = title(
            """{"id": 1, "typa": "tvSeries", "nama": "S",
                "episodes": [
                  {"episodeid": 1, "seasonnum": 1, "episodenum": 1, "episodeinfo": {"wu": ["free"]}},
                  {"episodeid": 2, "seasonnum": 1, "episodenum": 2},
                  {"id": 3, "seasonnum": 1, "episodenum": 3},
                  {"episodeid": 4, "seasonnum": 1, "episodenum": 4}
                ],
                "episodewatch": [
                  {"episodeid": 2, "id": 1, "source": "roku", "viewcost": "ads"},
                  {"episodeid": 2, "id": 2, "source": "x", "viewcost": "Free"},
                  {"episodeid": "3", "id": 3, "source": "tubi", "viewcost": "free"},
                  {"episodeid": 4, "id": 4, "source": "tubi", "viewcost": "free"}
                ]}"""
        )
        val keys = EpisodeWatch.freeEpisodeKeys(detail.episodewatch)
        assertEquals(setOf("3", "4"), keys)
        val episodes = detail.episodes!!
        // The list decides: episode 1's old wu list no longer counts.
        assertFalse(EpisodeWatch.isFree(episodes[0], keys))
        // "ads" and "Free" aren't "free".
        assertFalse(EpisodeWatch.isFree(episodes[1], keys))
        // Without an episodeid, the id.
        assertTrue(EpisodeWatch.isFree(episodes[2], keys))
        assertTrue(EpisodeWatch.isFree(episodes[3], keys))
        assertEquals(emptySet<String>(), EpisodeWatch.freeEpisodeKeys(testJson.parseToJsonElement("[]")))
    }

    @Test
    fun withoutAnEpisodewatchListTheEpisodesOwnCostsDecide() {
        val detail = title(
            """{"id": 1, "typa": "tvSeries", "nama": "S",
                "episodes": [
                  {"episodeid": 1, "episodeinfo": {"wu": ["free", "plus"]}},
                  {"episodeid": 2, "episodeinfo": {"wu": ["ads"]}},
                  {"episodeid": 3, "wu": [], "episodeinfo": {"wu": ["free"]}},
                  {"episodeid": 4, "wu": "", "episodeinfo": {"wu": ["free"]}},
                  {"episodeid": 5}
                ]}"""
        )
        assertNull(EpisodeWatch.freeEpisodeKeys(detail.episodewatch))
        assertEquals(
            listOf(true, false, false, true, false),
            detail.episodes!!.map { EpisodeWatch.isFree(it, null) }
        )
    }

    @Test
    fun aPreparedPageHasItsSectionAndBadges() {
        val detail = EpisodeWatch.prepared(title(trueJustice))
        assertEquals(2, detail.watchEpisodes?.tiles?.size)
        assertEquals(setOf("1668068", "1443950"), detail.freeEpisodeKeys)
        val movie = EpisodeWatch.prepared(title("""{"id": 2, "typa": "movie", "nama": "M"}"""))
        assertNull(movie.watchEpisodes)
        assertNull(movie.freeEpisodeKeys)
    }

    @Test
    fun theSectionsTexts() {
        val model = modelOf(trueJustice)!!
        val plex = model.tiles[0]
        val row = plex.rows[0]
        assertEquals("1 episode", EpisodeWatchTexts.count(1))
        assertEquals("2 episodes", EpisodeWatchTexts.count(2))
        assertEquals("S2E1 “Vengeance is Mine”", EpisodeWatchTexts.singleLine(row))
        assertEquals("S2", EpisodeWatchTexts.singleLine(row.copy(label = "S2", name = "")))
        assertEquals("Watch S2E1 on Plex, free", EpisodeWatchTexts.chipDescription(row, plex, hidden = false))
        assertEquals(
            "Watch S2E1 on Plex, free, hidden in your preferences",
            EpisodeWatchTexts.chipDescription(row, plex, hidden = true)
        )
        assertEquals("Plex, free, 2 episodes", EpisodeWatchTexts.tileDescription(plex, hidden = false))
        assertEquals(
            "Prime Video on Apple Tv, add-on, 1 episode, hidden in your preferences",
            EpisodeWatchTexts.tileDescription(model.tiles[1], hidden = true)
        )
        assertEquals("Free · 2 episodes", EpisodeWatchTexts.sheetSubtitle(plex))
        assertEquals(
            "Free with ads · 2 episodes",
            EpisodeWatchTexts.sheetSubtitle(plex.copy(viewcost = "ads"))
        )
        assertEquals("S2E1 · Vengeance is Mine", EpisodeWatchTexts.rowText(row))
        assertEquals("Specials", EpisodeWatchTexts.rowText(row.copy(label = "Specials", name = "")))
        assertEquals("S2E1, Vengeance is Mine, opens Plex", EpisodeWatchTexts.rowDescription(row, plex))
        assertEquals("S2E1, opens Plex", EpisodeWatchTexts.rowDescription(row.copy(name = " "), plex))
    }

    @Test
    fun costsReadAsOnTheWebsite() {
        val costs = listOf("free", "ads", "sub", "subscription", "plus", "rent", "buy", "FREE", "other", null)
        assertEquals(
            listOf("FREE", "FREE", "SUB", "SUB", "PLUS", "RENT", "BUY", "FREE", "WATCH", "WATCH"),
            costs.map { ViewCosts.badgeText(it) }
        )
        assertEquals(
            listOf("free", "free with ads", "subscription", "subscription", "add-on", "rent", "buy", "free", "watch", "watch"),
            costs.map { ViewCosts.words(it) }
        )
        assertEquals("Free with ads", ViewCosts.capitalisedWords("ads"))
        assertEquals("Add-on", ViewCosts.capitalisedWords("plus"))
    }
}
