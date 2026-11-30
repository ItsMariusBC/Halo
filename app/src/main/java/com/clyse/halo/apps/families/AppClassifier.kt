/*
 * Copyright (C) 2026 Halo contributors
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

package com.clyse.halo.apps.families

import java.text.Normalizer

/**
 * Sorts an application into an [AppFamily] without any network access.
 *
 * The category an application declares is often missing or a catch-all, so the signals are
 * tried from the most to the least reliable: a table of well-known applications, the game
 * flag, the system roles the application fills, a precise declared category, then keywords
 * in its label and package name.
 */
object AppClassifier {
    private const val LABEL_WEIGHT = 3
    private const val PACKAGE_WEIGHT = 2

    // A keyword shorter than this only matches a whole word; longer ones also match its start
    private const val STEM_LENGTH = 4

    // From this length a keyword is also looked for inside the words of a package name,
    // which often glues several words together ("paidforstripe")
    private const val EMBEDDED_LENGTH = 6

    // Order used when two families score the same
    private val TIE_ORDER = listOf(
        AppFamily.GAMES, AppFamily.COMMUNICATION, AppFamily.MEDIA, AppFamily.FINANCE,
        AppFamily.INTERNET, AppFamily.SMART_HOME, AppFamily.UTILITIES
    )

    // Marks a keyword that only matches a whole word, whatever its length
    private const val WHOLE_WORD = '='

    private val KEYWORDS: Map<AppFamily, Set<String>> = mapOf(
        AppFamily.COMMUNICATION to words(
            """
            mail email messag messenger sms mms chat call phone telephone dialer contact
            social dating rencontre meet talk voip forum community communaute voicemail
            instagram facebook whatsapp telegram snapchat twitter discord linkedin reddit
            """
        ),
        AppFamily.INTERNET to words(
            """
            browser navigateur web search recherche shop store boutique market marche
            mall deal coupon delivery livraison food pizza burger restaurant resto eats
            grocery courses supermarche superette news actu journal presse magazine
            download torrent assistant gpt wiki taxi ride bike flight hotel travel voyage trip
            booking ticket billet airline airways amazon ebay aliexpress shein temu
            zara zalando ikea uber airbnb ryanair easyjet mcdo mcdonald domino kfc
            starbucks chrome firefox
            """
        ),
        AppFamily.GAMES to words(
            """
            game jeu jeux puzzle casino poker arcade quest saga clash racing rpg quiz
            chess sudoku solitaire bingo slots simulator tycoon survival zombie idle
            merge battle war heroes legends dungeon ninja nintendo playstation xbox
            steam gaming loto bet
            """
        ),
        AppFamily.MEDIA to words(
            """
            musi audio radio podcast video tv stream movi film cinema player lecteur
            photo foto camera gallery galerie image picture editor dj sound song
            karaoke book ebook reader comic manga anime draw dessin paint sketch art
            beat guitar piano lyrics tube youtube netflix spotify deezer tiktok
            twitch
            """
        ),
        AppFamily.FINANCE to words(
            """
            bank banq credit finan invest trading crypto bitcoin budget compta insur
            assur tax impot pay payment wallet bourse epargne saving money stripe
            paypal revolut banking bnpparibas hsbc barclays santander monzo boursorama
            fortuneo cetelem binance coinbase
            """
        ),
        AppFamily.SMART_HOME to words(
            """
            =home hue iot domoti thermostat zigbee tuya smarthome smartthings alexa
            =nest tapo lighting
            """
        ),
        AppFamily.UTILITIES to words(
            """
            calc clock horloge alarm timer calend agenda note
            memo task todo file fichier folder dossier scan pdf print impr wifi vpn ssh
            ftp nfc auth pass password fit fitness health sante sport workout gym yoga
            weather meteo remote tool outil setting reglage
            parametr config clean boost antivir secur backup sauvegard keyboard clavier
            launcher theme wallpaper icon learn lingo educ school ecole cours dict
            translat traduc map maps gps navigation energ elec gaz eau water
            ident gouv gov manager gestion record
            """
        )
    )

    // Package name segments that say nothing about what an application does
    private val GENERIC_SEGMENTS = words(
        """
        app apps android mobile www free pro lite plus beta release prod client
        official global main
        """
    )

    private val DIACRITICS = Regex("\\p{Mn}+")
    private val NOT_ALPHANUMERIC = Regex("[^a-z0-9]+")
    private val CAMEL_CASE = Regex("(?<=[a-z])(?=[A-Z])")

    fun classify(signals: AppSignals): AppFamily =
        KnownApps.familyOf(signals.packageName)
            ?: AppFamily.GAMES.takeIf { signals.isGame || signals.declaredCategory == AppSignals.CATEGORY_GAME }
            ?: signals.capabilities.minByOrNull { it.ordinal }?.family
            ?: declaredFamily(signals.declaredCategory)
            ?: keywordFamily(signals)
            ?: AppFamily.UTILITIES

    // "Productivity" and "accessibility" are left out: applications of every kind are filed
    // under them, and they lead to the utilities family anyway when nothing else matches
    private fun declaredFamily(category: Int): AppFamily? = when (category) {
        AppSignals.CATEGORY_AUDIO,
        AppSignals.CATEGORY_VIDEO,
        AppSignals.CATEGORY_IMAGE -> AppFamily.MEDIA
        AppSignals.CATEGORY_SOCIAL -> AppFamily.COMMUNICATION
        AppSignals.CATEGORY_NEWS -> AppFamily.INTERNET
        AppSignals.CATEGORY_MAPS -> AppFamily.UTILITIES
        else -> null
    }

    private fun keywordFamily(signals: AppSignals): AppFamily? {
        val labelWords = tokens(signals.label)
        // The first segment is the top-level domain of the publisher ("com", "ai", "tv"...)
        val packageWords = tokens(signals.packageName.substringAfter('.'))
            .filterNot { it in GENERIC_SEGMENTS }

        val scores = TIE_ORDER.associateWith { family ->
            val keywords = KEYWORDS.getValue(family)

            LABEL_WEIGHT * labelWords.count { matches(it, keywords) } +
                    PACKAGE_WEIGHT * packageWords.count { matches(it, keywords) || embeds(it, keywords) }
        }

        // maxByOrNull keeps the first of equal scores, which follows TIE_ORDER
        return scores.entries
            .maxByOrNull { it.value }
            ?.takeIf { it.value > 0 }
            ?.key
    }

    private fun matches(word: String, keywords: Set<String>): Boolean =
        word in keywords || "$WHOLE_WORD$word" in keywords || keywords.any {
            it.length >= STEM_LENGTH && it[0] != WHOLE_WORD && word.startsWith(it)
        }

    // "YouTube" gives "you", "tube" and "youtube": brands are often written in camel case
    private fun embeds(word: String, keywords: Set<String>): Boolean =
        keywords.any { it.length >= EMBEDDED_LENGTH && it[0] != WHOLE_WORD && it in word }

    private fun tokens(text: String): List<String> {
        val plain = Normalizer.normalize(text, Normalizer.Form.NFD).replace(DIACRITICS, "")

        return listOf(plain, plain.replace(CAMEL_CASE, " "))
            .flatMap { it.lowercase().split(NOT_ALPHANUMERIC) }
            .filter(String::isNotEmpty)
            .distinct()
    }

    private fun words(list: String): Set<String> =
        list.split(Regex("\\s+")).filter(String::isNotEmpty).toSet()
}
