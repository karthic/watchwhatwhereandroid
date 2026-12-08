package com.watchwhatwhere.app.data.model

import com.watchwhatwhere.app.data.repository.SiteJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/** Spec F9: the provider and company info files, the description's italics, the country flag. */
class PageInfoTest {

    private fun provider(json: String) = PageInfoJson.provider(SiteJson.parse(json))
    private fun company(json: String) = PageInfoJson.company(SiteJson.parse(json))

    @Test
    fun aProviderInfoFileIsRead() {
        val info = provider(
            """{"source": "aetv", "nama": "A&E",
                "logo": "https://www.watchwhatwhere.com/cachedimages/89/5c/895cb7f9fe23fe3a2f1d74446c9a3cc4.jpg",
                "homepage": "https://www.aetv.com/", "description": "Originally established in 1984.\n\nTrue crime."}"""
        )
        assertEquals(
            PageInfo(
                name = "A&E",
                logoUrl = "https://watchwhatwhere.com/cachedimagessmall/89/5c/895cb7f9fe23fe3a2f1d74446c9a3cc4.jpg",
                country = null,
                homepage = "https://www.aetv.com/",
                description = "Originally established in 1984.\n\nTrue crime."
            ),
            info
        )
    }

    @Test
    fun aProviderInfoNeedsItsSource() {
        assertNull(provider("{}"))
        assertNull(provider("[]"))
        assertNull(provider("""{"nama": "A&E", "description": "x"}"""))
        assertNull(provider("""{"source": "", "nama": "A&E"}"""))
        assertNull(provider("""{"source": 12, "nama": "A&E"}"""))
        assertNull(provider("""{"error": true, "a": 1}"""))
    }

    @Test
    fun missingAndWrongFieldsAreLeftOut() {
        val info = provider("""{"source": "x", "nama": " ", "logo": 5, "homepage": "", "description": null}""")
        assertEquals(PageInfo(name = null, logoUrl = null, country = null, homepage = null, description = null), info)
    }

    @Test
    fun aCompanyInfoFileIsRead() {
        val info = company(
            """{"id": 101800, "nama": "Juan \"Elvis\" Pereyra",
                "logo_path": "https://watchwhatwhere.com/cachedimages/9f/1d/9f1d79a5a973a42f40efef2858c6b556.png",
                "logo_path_small": "https://watchwhatwhere.com/cachedimagessmall/9f/1d/small.png",
                "origin_country": "ar", "homepage": "http://example.com/films", "description": "Established with *La H*."}"""
        )
        assertEquals(
            PageInfo(
                name = "Juan \"Elvis\" Pereyra",
                logoUrl = "https://watchwhatwhere.com/cachedimagessmall/9f/1d/small.png",
                country = "AR",
                homepage = "http://example.com/films",
                description = "Established with *La H*."
            ),
            info
        )
    }

    @Test
    fun aCompanyWithoutASmallLogoUsesTheSmallCopyOfTheBigOne() {
        val info = company(
            """{"id": "7", "logo_path": "https://watchwhatwhere.com/cachedimages/16/ea/16ea.png", "logo_path_small": null,
                "origin_country": "", "homepage": "", "description": null}"""
        )
        assertEquals("https://watchwhatwhere.com/cachedimagessmall/16/ea/16ea.png", info?.logoUrl)
        assertNull(info?.country)
        assertNull(info?.homepage)
        assertNull(info?.description)
    }

    @Test
    fun aCompanyInfoNeedsAnId() {
        assertNull(company("{}"))
        assertNull(company("""{"nama": "Studio"}"""))
        assertNull(company("""{"id": 0, "nama": "Studio"}"""))
        assertNull(company("""{"id": "", "nama": "Studio"}"""))
        assertNull(company("""{"id": null, "nama": "Studio"}"""))
        assertEquals("Studio", company("""{"id": 12, "nama": "Studio"}""")?.name)
    }

    @Test
    fun onlyWebAddressesAreWebsites() {
        assertEquals("https://www.aetv.com/", PageInfoJson.homepage(" https://www.aetv.com/ "))
        assertEquals("HTTP://EXAMPLE.COM", PageInfoJson.homepage("HTTP://EXAMPLE.COM"))
        assertNull(PageInfoJson.homepage("www.aetv.com"))
        assertNull(PageInfoJson.homepage("javascript:alert(1)"))
        assertNull(PageInfoJson.homepage("mailto:info@example.com"))
        assertNull(PageInfoJson.homepage("https://"))
        assertNull(PageInfoJson.homepage("https://exa mple.com"))
        assertNull(PageInfoJson.homepage(""))
        assertNull(PageInfoJson.homepage(null))
    }

    @Test
    fun singleAsterisksMakeItalics() {
        assertEquals(
            listOf(
                InfoTextSegment("Established in 2011 with the release of ", italic = false),
                InfoTextSegment("La H", italic = true),
                InfoTextSegment(", then ", italic = false),
                InfoTextSegment("Rojo", italic = true),
                InfoTextSegment(".", italic = false)
            ),
            InfoTexts.segments("Established in 2011 with the release of *La H*, then *Rojo*.")
        )
    }

    @Test
    fun nothingElseIsReadAsMarkup() {
        val plain = { text: String -> listOf(InfoTextSegment(text, italic = false)) }
        assertEquals(plain("A **bold** claim"), InfoTexts.segments("A **bold** claim"))
        assertEquals(plain("5 * 3 * 2"), InfoTexts.segments("5 * 3 * 2"))
        assertEquals(plain("*Across\nlines*"), InfoTexts.segments("*Across\nlines*"))
        assertEquals(plain("[a link](https://example.com)"), InfoTexts.segments("[a link](https://example.com)"))
        assertEquals(emptyList<InfoTextSegment>(), InfoTexts.segments(""))
    }

    @Test
    fun paragraphBreaksAreKept() {
        assertEquals(
            listOf(
                InfoTextSegment("First.\n\n", italic = false),
                InfoTextSegment("Title", italic = true),
                InfoTextSegment(" second.", italic = false)
            ),
            InfoTexts.segments("First.\n\n*Title* second.")
        )
    }

    @Test
    fun aCountryCodeHasItsFlag() {
        assertEquals("🇺🇸", InfoTexts.flag("US"))
        assertEquals("🇬🇧 GB", InfoTexts.countryText("GB"))
        assertNull(InfoTexts.flag("USA"))
        assertNull(InfoTexts.flag("us"))
        assertNull(InfoTexts.flag("U1"))
        assertEquals("USA", InfoTexts.countryText("USA"))
    }

    @Test
    fun theCountryIsNamedInTheDeviceLanguage() {
        assertEquals("Country: United States", InfoTexts.countryDescription("US", Locale.ENGLISH))
        assertEquals("Country: Allemagne", InfoTexts.countryDescription("DE", Locale.FRENCH))
        assertEquals("Country: XYZ", InfoTexts.countryDescription("XYZ", Locale.ENGLISH))
    }
}
