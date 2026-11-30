package com.watchwhatwhere.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class ImageUrlsTest {

    @Test
    fun theSmallImageIsAlwaysUsed() {
        val small = "https://watchwhatwhere.com/cachedimagessmall/ab/cd/x.jpg"
        val big = "https://watchwhatwhere.com/cachedimages/ab/cd/x.jpg"
        assertEquals(small, ImageUrls.small(small, big))
        // Only a big URL: its small copy (the site serves only that anyway), never the big one.
        assertEquals(small, ImageUrls.small(null, big))
        assertEquals(small, ImageUrls.small("", big))
        assertEquals(small, ImageUrls.normalize("https://www.watchwhatwhere.com/cachedimages/ab/cd/x.jpg"))
        assertNull(ImageUrls.small(null, null))
        assertNull(ImageUrls.small(" ", ""))
    }

    @Test
    fun otherImagesAreLeftAlone() {
        val logo = "https://watchwhatwhere.com/img/static/966dcb6d476fbca5ae82fa6e4a197e25.png"
        assertEquals(logo, ImageUrls.normalize(logo))
        assertEquals(logo, ImageUrls.normalize("https://www.watchwhatwhere.com/img/static/966dcb6d476fbca5ae82fa6e4a197e25.png"))
        assertEquals("https://img.youtube.com/vi/x/0.jpg", ImageUrls.normalize("https://img.youtube.com/vi/x/0.jpg"))
    }

    @Test
    fun modelsPreferSmallImages() {
        val item = TitleItem(id = 1, nama = "A", typa = "movie", posterPath = "https://watchwhatwhere.com/cachedimages/p.jpg")
        assertEquals("https://watchwhatwhere.com/cachedimagessmall/p.jpg", item.posterUrl)
        val data = TitleData(posterPathSmall = "https://watchwhatwhere.com/cachedimagessmall/p.jpg")
        assertEquals(data.posterUrl, data.backdropUrl)      // no backdrop: the poster
        val cast = CastMember(profilePath = "https://watchwhatwhere.com/cachedimages/c.jpg", profilePathSmall = "https://watchwhatwhere.com/cachedimagessmall/c2.jpg")
        assertEquals("https://watchwhatwhere.com/cachedimagessmall/c2.jpg", cast.profileUrl)
    }

    @Test
    fun watchOptionsGoThroughTheSitesClickRedirect() {
        val url = WatchUrl(id = 5127097, titleid = 108637, pageurl = "https://tv.apple.com/x")
        val expected = "https://watchwhatwhere.com/watch/" +
            Base64.getEncoder().encodeToString("""{"id":108637,"wid":5127097}""".toByteArray())
        assertEquals(expected, url.clickUrl)
        assertEquals("https://tv.apple.com/x", url.copy(titleid = null).clickUrl)
        assertNull(url.copy(pageurl = null).clickUrl)
    }
}
