/*
 * Copyright (C) 2026 Yutila
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.stario.launcher.apps.families

import com.stario.launcher.apps.families.AppFamily.COMMUNICATION
import com.stario.launcher.apps.families.AppFamily.FINANCE
import com.stario.launcher.apps.families.AppFamily.GAMES
import com.stario.launcher.apps.families.AppFamily.INTERNET
import com.stario.launcher.apps.families.AppFamily.MEDIA
import com.stario.launcher.apps.families.AppFamily.SMART_HOME
import com.stario.launcher.apps.families.AppFamily.UTILITIES
import org.junit.Assert.assertEquals
import org.junit.Test

class AppClassifierTest {
    private fun classify(
        packageName: String,
        label: String = "",
        declaredCategory: Int = AppSignals.CATEGORY_UNDEFINED,
        isGame: Boolean = false,
        vararg capabilities: Capability
    ) = AppClassifier.classify(
        AppSignals(packageName, label, declaredCategory, isGame, capabilities.toSet())
    )

    @Test
    fun knownPackagesAreClassifiedByName() {
        assertEquals(COMMUNICATION, classify("com.whatsapp"))
        assertEquals(COMMUNICATION, classify("org.telegram.messenger"))
        assertEquals(INTERNET, classify("com.android.chrome"))
        assertEquals(INTERNET, classify("com.amazon.mShop.android.shopping"))
        assertEquals(MEDIA, classify("com.spotify.music"))
        assertEquals(MEDIA, classify("com.netflix.mediaclient"))
        assertEquals(UTILITIES, classify("com.google.android.apps.maps"))
        assertEquals(UTILITIES, classify("com.android.settings"))
        assertEquals(FINANCE, classify("com.paypal.android.p2pmobile"))
        assertEquals(SMART_HOME, classify("com.philips.lighting.hue2"))
    }

    @Test
    fun gamesAreRecognisedFromTheSystemFlags() {
        assertEquals(GAMES, classify("com.acme.xyz", isGame = true))
        assertEquals(
            GAMES,
            classify("com.acme.xyz", declaredCategory = AppSignals.CATEGORY_GAME)
        )
    }

    @Test
    fun declaredCategoriesMapToFamilies() {
        assertEquals(MEDIA, classify("com.acme.xyz", declaredCategory = AppSignals.CATEGORY_AUDIO))
        assertEquals(MEDIA, classify("com.acme.xyz", declaredCategory = AppSignals.CATEGORY_VIDEO))
        assertEquals(MEDIA, classify("com.acme.xyz", declaredCategory = AppSignals.CATEGORY_IMAGE))
        assertEquals(
            COMMUNICATION,
            classify("com.acme.xyz", declaredCategory = AppSignals.CATEGORY_SOCIAL)
        )
        assertEquals(INTERNET, classify("com.acme.xyz", declaredCategory = AppSignals.CATEGORY_NEWS))
        assertEquals(UTILITIES, classify("com.acme.xyz", declaredCategory = AppSignals.CATEGORY_MAPS))
        assertEquals(
            UTILITIES,
            classify("com.acme.xyz", declaredCategory = AppSignals.CATEGORY_PRODUCTIVITY)
        )
    }

    @Test
    fun capabilitiesClassifyUnknownApps() {
        assertEquals(COMMUNICATION, classify("com.acme.xyz", capabilities = arrayOf(Capability.DIALER)))
        assertEquals(COMMUNICATION, classify("com.acme.xyz", capabilities = arrayOf(Capability.MESSAGING)))
        assertEquals(COMMUNICATION, classify("com.acme.xyz", capabilities = arrayOf(Capability.EMAIL)))
        assertEquals(INTERNET, classify("com.acme.xyz", capabilities = arrayOf(Capability.BROWSER)))
        assertEquals(MEDIA, classify("com.acme.xyz", capabilities = arrayOf(Capability.CAMERA)))
        assertEquals(MEDIA, classify("com.acme.xyz", capabilities = arrayOf(Capability.MUSIC)))
        assertEquals(UTILITIES, classify("com.acme.xyz", capabilities = arrayOf(Capability.CALCULATOR)))
    }

    @Test
    fun keywordsInTheLabelClassifyUnknownApps() {
        assertEquals(MEDIA, classify("com.acme.xyz", "Photo Editor"))
        assertEquals(FINANCE, classify("com.acme.xyz", "Ma Banque"))
        assertEquals(FINANCE, classify("com.acme.xyz", "Crypto Wallet"))
        assertEquals(SMART_HOME, classify("com.acme.xyz", "Acme Thermostat"))
        assertEquals(INTERNET, classify("com.acme.xyz", "Pizza Delivery"))
        assertEquals(COMMUNICATION, classify("com.acme.xyz", "Messagerie"))
        assertEquals(GAMES, classify("com.acme.xyz", "Puzzle Quest"))
    }

    @Test
    fun keywordsInThePackageNameClassifyUnknownApps() {
        assertEquals(GAMES, classify("com.acme.puzzlegame"))
        assertEquals(MEDIA, classify("com.acme.musicPlayer"))
        assertEquals(COMMUNICATION, classify("org.acme.mail"))
        assertEquals(UTILITIES, classify("com.acme.calculator"))
        // Package names often glue words together
        assertEquals(FINANCE, classify("com.acme.paidforstripe"))
        assertEquals(FINANCE, classify("net.acmebanking.myaccounts"))
    }

    @Test
    fun keywordsIgnoreCaseAndAccents() {
        assertEquals(UTILITIES, classify("com.acme.xyz", "Météo"))
        assertEquals(MEDIA, classify("com.acme.xyz", "MUSIQUE"))
        assertEquals(UTILITIES, classify("com.acme.xyz", "Paramètres"))
    }

    @Test
    fun keywordsOnlyMatchWholeWordsOrTheirStart() {
        // "art" is a media keyword but must not match inside "smart" or "party"
        assertEquals(UTILITIES, classify("com.acme.xyz", "Smart Party"))
        // "home" only counts as a whole word
        assertEquals(SMART_HOME, classify("com.acme.xyz", "Acme Home"))
        assertEquals(UTILITIES, classify("com.acme.xyz", "Homescreen Setup"))
        // "tv" must not match inside "activity"
        assertEquals(UTILITIES, classify("com.acme.activity"))
    }

    @Test
    fun genericPackageSegmentsAreIgnored() {
        // "android", "app" and "mobile" say nothing about what the app does
        assertEquals(UTILITIES, classify("com.acme.android.app.mobile"))
    }

    @Test
    fun unknownAppsFallBackToUtilities() {
        assertEquals(UTILITIES, classify("com.acme.xyz", "Xyz"))
    }

    @Test
    fun knownPackageWinsOverTheDeclaredCategory() {
        assertEquals(
            COMMUNICATION,
            classify("com.whatsapp", declaredCategory = AppSignals.CATEGORY_PRODUCTIVITY)
        )
    }

    @Test
    fun declaredCategoryWinsOverKeywords() {
        assertEquals(
            GAMES,
            classify("com.acme.xyz", "Music Tiles", declaredCategory = AppSignals.CATEGORY_GAME)
        )
    }

    @Test
    fun capabilityWinsOverKeywords() {
        // A browser called "Photo Browser" is still a browser
        assertEquals(
            INTERNET,
            classify("com.acme.xyz", "Photo Surf", capabilities = arrayOf(Capability.BROWSER))
        )
    }

    @Test
    fun theLabelWeighsMoreThanThePackageName() {
        assertEquals(MEDIA, classify("com.acme.shop", "Video Player"))
    }

    @Test
    fun aVagueDeclaredCategoryLosesToMorePreciseSignals() {
        // Many applications are filed under "productivity" whatever they do
        assertEquals(
            MEDIA,
            classify("com.acme.xyz", "Acme Audio", AppSignals.CATEGORY_PRODUCTIVITY)
        )
        assertEquals(
            COMMUNICATION,
            classify(
                "com.acme.xyz", "Acme", AppSignals.CATEGORY_PRODUCTIVITY,
                capabilities = arrayOf(Capability.MESSAGING)
            )
        )
        assertEquals(UTILITIES, classify("com.acme.xyz", "Acme", AppSignals.CATEGORY_PRODUCTIVITY))
    }

    @Test
    fun theDomainSuffixOfThePackageNameIsIgnored() {
        // "ai" is a keyword, but here it is only the top-level domain of the publisher
        assertEquals(UTILITIES, classify("ai.acme.xyz"))
        assertEquals(UTILITIES, classify("tv.acme.xyz"))
    }

    @Test
    fun famousNamesInTheLabelClassifyUnofficialClients() {
        assertEquals(COMMUNICATION, classify("com.acme.xyz", "Instagram"))
        assertEquals(MEDIA, classify("com.acme.xyz", "YouTube Morphe"))
        assertEquals(INTERNET, classify("com.acme.xyz", "McDo+"))
    }

    @Test
    fun wordsThatSayLittleAreNotKeywords() {
        assertEquals(UTILITIES, classify("com.acme.xyz", "Keys Cafe"))
    }
}
