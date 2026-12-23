package com.scramblock.app.guard

import com.scramblock.app.data.Catalog
import com.scramblock.app.data.InstallBlock
import com.scramblock.app.data.SiteBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExactBlocksTest {
    private fun app(pkg: String? = null, word: String? = null) = InstallBlock("a", pkg, word, null, 0)
    private fun domain(d: String) = SiteBlock("s", d, null, 0)
    private fun word(w: String) = SiteBlock("s", null, w, 0)

    @Test fun nameMatchesOnlyThatExactName() {
        val b = listOf(app(word = "Facebook"))
        assertEquals(b[0], Policy.matchingInstallBlock("com.facebook.katana", "Facebook", b))
        assertEquals(b[0], Policy.matchingInstallBlock("com.facebook.katana", " facebook ", b))
        assertNull(Policy.matchingInstallBlock("com.facebook.orca", "Messenger", b))
        assertNull(Policy.matchingInstallBlock("com.facebook.lite", "Facebook Lite", b))
        assertNull(Policy.matchingInstallBlock("com.facebook.lite", "Lite", b))
        // The package name alone never matches a typed name.
        assertNull(Policy.matchingInstallBlock("com.facebook.katana", null, b))
        assertNull(Policy.matchingInstallBlock("com.example.facebookhelper", "Helper", b))
    }

    @Test fun linkOrIdMatchesThatPackageOnly() {
        val b = listOf(app(pkg = "com.facebook.katana"))
        assertEquals(b[0], Policy.matchingInstallBlock("com.facebook.katana", "Facebook", b))
        assertNull(Policy.matchingInstallBlock("com.facebook.orca", "Messenger", b))
        assertNull(Policy.matchingInstallBlock("com.facebook.lite", "Facebook Lite", b))
    }

    @Test fun oldSavedWordEntryFollowsTheNewRule() {
        // Saved by an older version as "PUBG": still blocks the app named PUBG, nothing that merely contains it.
        val b = listOf(app(word = "PUBG"))
        assertEquals(b[0], Policy.matchingInstallBlock("com.tencent.ig", "PUBG", b))
        assertNull(Policy.matchingInstallBlock("com.tencent.ig", "PUBG MOBILE", b))
        assertNull(Policy.matchingInstallBlock("com.pubg.helper", "Helper", b))
    }

    @Test fun domainCoversWwwMAndMobileOnly() {
        val b = domain("facebook.com")
        for (h in listOf("facebook.com", "www.facebook.com", "m.facebook.com", "mobile.facebook.com"))
            assertTrue(h, b.matches(h, h))
        for (h in listOf("business.facebook.com", "web.facebook.com", "notfacebook.com", "facebook.com.evil.example", "fb.com"))
            assertFalse(h, b.matches(h, h))
    }

    @Test fun siteWordMatchesOnlyTheSiteOfThatName() {
        val b = word("facebook")
        for (h in listOf("facebook.com", "www.facebook.com", "m.facebook.com", "facebook.net", "facebook.co.uk", "facebook.com.bd"))
            assertTrue(h, b.matches(h, "https://$h/"))
        for (h in listOf("notfacebook.com", "facebookfans.com", "business.facebook.com", "example.com"))
            assertFalse(h, b.matches(h, "https://$h/"))
        // An address that only mentions the word elsewhere is left alone.
        assertFalse(b.matches("google.com", "google.com/search?q=facebook"))
    }

    @Test fun sessionSiteMatching() {
        assertTrue(Catalog.hostMatches("www.youtube.com", "youtube.com"))
        assertTrue(Catalog.hostMatches("m.youtube.com", "youtube.com"))
        assertFalse(Catalog.hostMatches("music.youtube.com", "youtube.com"))
        assertFalse(Catalog.hostMatches("youtube.com", "music.youtube.com"))
        assertTrue(Catalog.hostMatches("music.youtube.com", "music.youtube.com"))
    }
}
