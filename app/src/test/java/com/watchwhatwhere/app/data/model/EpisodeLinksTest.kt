package com.watchwhatwhere.app.data.model

import com.watchwhatwhere.app.data.testJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Spec F5: an episode card opens the episode; an episode page links back to its series. */
class EpisodeLinksTest {

    private fun title(text: String): TitleDetail = testJson.decodeFromString(TitleDetail.serializer(), text)

    /** /jsonc/title/1443950 (trimmed): S2 E4 "All In" of "True Justice". */
    private val episodePage = """
        {
          "id": 1443950,
          "typa": "tvEpisode",
          "nama": "All In",
          "rating": 120,
          "genres": ["Action", "Crime", "Drama"],
          "episodeinfo": {"id": 24211702, "titleid": 8627357, "episodeid": 1443950, "seasonnum": 2, "episodenum": 4},
          "maintitle": {
            "id": 8627357,
            "nama": "True Justice",
            "typa": "tvSeries",
            "rating": 12304.0,
            "poster_path_small": "https://watchwhatwhere.com/cachedimagessmall/72/bd/72bd5929876f9940f5c036f6441fbc9e.jpg",
            "startYear": "2010",
            "wu": ["free"]
          },
          "episodes": []
        }
    """.trimIndent()

    @Test
    fun theEpisodePageLinksToItsSeries() {
        val link = EpisodeLinks.seriesOf(title(episodePage))
        assertEquals(
            SeriesLink(
                seriesId = 8627357,
                name = "True Justice",
                posterUrl = "https://watchwhatwhere.com/cachedimagessmall/72/bd/72bd5929876f9940f5c036f6441fbc9e.jpg",
                season = 2,
                episode = 4
            ),
            link
        )
    }

    @Test
    fun aSeriesPagesEmptyObjectsAreNoLink() {
        val series = title(
            """{"id":8627357,"typa":"tvSeries","nama":"True Justice","maintitle":{},"episodeinfo":{},"episodes":[]}"""
        )
        assertNull(EpisodeLinks.seriesOf(series))
        assertNull(EpisodeLinks.seriesId(series.maintitle))
        assertNull(EpisodeLinks.positionOf(series.episodeinfo))
    }

    @Test
    fun anEpisodeWithoutAUsableSeriesHasNoLink() {
        for (maintitle in listOf("{}", "[]", "null", "\"x\"", """{"nama":"No id"}""", """{"id":0}""")) {
            val page = title("""{"id":1,"typa":"tvEpisode","nama":"E","maintitle":$maintitle}""")
            assertNull(maintitle, EpisodeLinks.seriesOf(page))
        }
    }

    @Test
    fun numbersMayBeStringsAndTheSeasonNeedsBothParts() {
        val page = title(
            """{"id":1,"typa":"tvEpisode","nama":"E","maintitle":{"id":"77","nama":" Show "},"episodeinfo":{"seasonnum":"0","episodenum":"3"}}"""
        )
        assertEquals(SeriesLink(77, "Show", null, season = 0, episode = 3), EpisodeLinks.seriesOf(page))
        val noEpisode = title(
            """{"id":1,"typa":"tvEpisode","nama":"E","maintitle":{"id":77},"episodeinfo":{"seasonnum":2}}"""
        )
        assertEquals(SeriesLink(77, "", null, season = null, episode = null), EpisodeLinks.seriesOf(noEpisode))
    }

    @Test
    fun onlyEpisodePagesLinkBack() {
        val movie = title("""{"id":5,"typa":"movie","nama":"M","maintitle":{"id":77,"nama":"Show"}}""")
        assertNull(EpisodeLinks.seriesOf(movie))
    }

    @Test
    fun anEpisodeOpensEpisodeidThenIdThenItsInfoId() {
        assertEquals(10L, Episode(episodeid = 10, id = 20, episodeinfo = EpisodeInfo(id = 30)).titleId)
        assertEquals(20L, Episode(id = 20, episodeinfo = EpisodeInfo(id = 30)).titleId)
        assertEquals(30L, Episode(episodeinfo = EpisodeInfo(id = 30)).titleId)
        assertEquals(20L, Episode(episodeid = 0, id = 20).titleId)
        assertNull(Episode(name = "No id").titleId)
    }

    @Test
    fun episodesOfASeriesPageDecodeTheirIds() {
        val series = title(
            """
            {"id":8627357,"typa":"tvSeries","nama":"True Justice","maintitle":{},"episodeinfo":{},
             "episodes":[{"episodeid":"1443950","seasonnum":2,"episodenum":4,"name":"All In","id":1443950,
                          "episodeinfo":{"id":1443950,"nama":"All In","typa":"tvEpisode"}}]}
            """.trimIndent()
        )
        assertEquals(1443950L, series.episodes?.single()?.titleId)
    }
}
