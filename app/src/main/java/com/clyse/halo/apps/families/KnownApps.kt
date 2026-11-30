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

/**
 * Widely used applications whose family cannot be guessed reliably from their name.
 * Everything else goes through the rules of [AppClassifier].
 */
internal object KnownApps {
    private const val COMMUNICATION = """
        com.whatsapp com.whatsapp.w4b org.telegram.messenger org.thoughtcrime.securesms
        com.facebook.orca com.facebook.katana com.facebook.lite com.instagram.android
        com.instagram.barcelona com.twitter.android com.snapchat.android com.discord
        com.reddit.frontpage com.linkedin.android com.pinterest com.tumblr com.viber.voip
        com.skype.raider com.microsoft.teams us.zoom.videomeetings com.Slack
        com.google.android.apps.tachyon com.google.android.apps.meetings
        com.google.android.apps.messaging com.google.android.gm com.google.android.dialer
        com.google.android.contacts com.android.contacts com.android.dialer com.android.mms
        com.android.messaging com.samsung.android.messaging com.samsung.android.dialer
        com.samsung.android.app.contacts com.microsoft.office.outlook
        com.yahoo.mobile.client.android.mail ch.protonmail.android com.fsck.k9
        com.tencent.mm jp.naver.line.android com.kakao.talk com.bumble.app com.tinder
        co.hinge.app org.mastodon.android com.bereal.ft com.truecaller im.vector.app
        ch.threema.app com.wire com.vkontakte.android com.quora.android
    """

    private const val INTERNET = """
        com.android.chrome com.chrome.beta org.mozilla.firefox org.mozilla.focus
        com.brave.browser com.microsoft.emmx com.opera.browser com.opera.mini.native
        com.duckduckgo.mobile.android com.sec.android.app.sbrowser com.vivaldi.browser
        org.torproject.torbrowser com.kiwibrowser.browser
        com.google.android.googlequicksearchbox com.google.android.apps.googleassistant
        com.google.android.apps.bard com.google.ar.lens com.openai.chatgpt
        com.anthropic.claude ai.perplexity.app.android ai.x.grok com.microsoft.copilot
        com.android.vending org.fdroid.fdroid com.sec.android.app.samsungapps
        com.aurora.store com.amazon.venezia
        com.amazon.mShop.android.shopping com.ebay.mobile com.alibaba.aliexpresshd
        com.einnovation.temu com.zzkko com.shopify.arrive com.etsy.android fr.vinted
        fr.leboncoin de.zalando.mobile com.contextlogic.wish com.walmart.android
        com.wallapop
        com.ubercab.eats com.deliveroo.orderapp com.dd.doordash com.grubhub.android
        com.mcdonalds.app com.starbucks.mobilecard com.app.tgtg
        com.global.foodpanda.android
        com.airbnb.android com.booking com.tripadvisor.tripadvisor com.ubercab
        me.lyft.android ee.mtakso.client com.grabtaxi.passenger com.expedia.bookings
        net.skyscanner.android.main de.flixbus.app com.thetrainline com.comuto
        com.ryanair.cheapflights com.mttnow.droid.easyjet com.volotea.droid
        com.vsct.vsc.mobile.horaireetresa.android com.mobillium.airalo
        com.inditex.zara com.dhgate.buyermob com.whatnot_mobile com.venteprivee
        de.thomann com.fiverr.fiverr com.lafourchette.lafourchette
        ai.mainfunc.genspark tech.butterfly.app
        com.google.android.apps.magazines flipboard.app com.nytimes.android
        bbc.mobile.news.ww com.cnn.mobile.android.phone org.wikipedia
        com.google.android.apps.docs com.dropbox.android com.microsoft.skydrive
        com.box.android mega.privacy.android.app com.nextcloud.client
        com.dubox.drive com.infomaniak.drive
    """

    private const val GAMES = """
        com.google.android.play.games com.samsung.android.game.gamehome
        com.valvesoftware.android.steam.community com.microsoft.xboxone.smartglass
        com.scee.psxandroid com.mojang.minecraftpe com.roblox.client
        com.tencent.ig com.activision.callofduty.shooter com.kiloo.subwaysurf
        com.innersloth.spacemafia com.miHoYo.GenshinImpact com.epicgames.fortnite
        com.chess com.plato.android
    """

    private const val MEDIA = """
        com.spotify.music com.apple.android.music deezer.android.app
        com.soundcloud.android com.amazon.mp3 com.aspiro.tidal com.pandora.android
        com.shazam.android com.bandcamp.android com.sec.android.app.music
        com.google.android.music com.audible.application
        com.google.android.apps.podcasts au.com.shiftyjelly.pocketcasts
        com.bambuna.podcastaddict org.videolan.vlc com.mxtech.videoplayer.ad
        com.plexapp.android org.jellyfin.mobile org.xbmc.kodi
        com.google.android.youtube com.netflix.mediaclient com.disney.disneyplus
        com.amazon.avod.thirdpartyclient com.wbd.stream com.hulu.plus
        tv.twitch.android.app com.google.android.videos com.canal.android.canal
        fr.m6.m6replay com.zhiliaoapp.musically com.ss.android.ugc.trill
        com.vimeo.android.videoapp com.dailymotion.dailymotion
        com.crunchyroll.crunchyroid tv.molotov.app
        com.google.android.apps.photos com.google.android.GoogleCamera
        com.sec.android.app.camera com.android.camera com.android.camera2
        com.sec.android.gallery3d com.android.gallery3d com.adobe.lrmobile
        com.adobe.psmobile com.niksoftware.snapseed com.vsco.cam com.picsart.studio
        com.canva.editor com.lemon.lvoverseas com.camerasideas.instashot
        com.amazon.kindle com.google.android.apps.books com.sec.penup
        com.nothing.smartcenter
    """

    private const val FINANCE = """
        com.google.android.apps.walletnfcrel com.samsung.android.spay
        com.paypal.android.p2pmobile com.revolut.revolut com.revolut.business
        com.transferwise.android com.venmo com.squareup.cash com.myklarnamobile
        de.number26.android co.uk.getmondo com.binance.dev com.coinbase.android
    """

    private const val SMART_HOME = """
        com.google.android.apps.chromecast.app com.samsung.android.oneconnect
        com.philips.lighting.hue2 io.homeassistant.companion.android
        com.amazon.dee.app com.tplink.iot com.tuya.smart com.tuya.smartlife
        com.xiaomi.smarthome
    """

    private const val UTILITIES = """
        com.android.settings com.android.deskclock com.google.android.deskclock
        com.sec.android.app.clockpackage com.android.calculator2
        com.google.android.calculator com.sec.android.app.popupcalculator
        com.google.android.calendar com.android.calendar com.samsung.android.calendar
        com.google.android.keep com.samsung.android.app.notes
        com.google.android.apps.tasks com.samsung.android.app.reminder
        com.google.android.apps.nbu.files com.sec.android.app.myfiles
        com.android.documentsui com.google.android.documentsui
        com.google.android.apps.translate com.deepl.mobiletranslator
        com.google.android.apps.authenticator2 com.authy.authy com.azure.authenticator
        com.x8bit.bitwarden com.lastpass.lpandroid com.onepassword.android
        proton.android.pass
        com.google.android.apps.maps com.waze com.here.app.maps net.osmand
        com.citymapper.app.release com.google.android.apps.fitness
        com.sec.android.app.shealth com.strava com.fitbit.FitbitMobile
        com.myfitnesspal.android
        com.microsoft.office.officehubrow notion.id com.todoist com.evernote
        com.adobe.reader com.nordvpn.android com.expressvpn.vpn
        com.wireguard.android org.zwanoo.android.speedtest com.termux
        com.github.android com.weather.Weather com.accuweather.android
        com.rarlab.rar com.google.android.apps.adm com.samsung.android.app.find
        com.samsung.android.goodlock com.samsung.knox.securefolder
        com.google.android.apps.kids.familylink com.google.android.apps.wellbeing
        com.samsung.android.forest com.sec.android.easyMover
        com.samsung.android.app.watchmanager com.google.android.apps.recorder
        com.sec.android.app.voicenote com.duolingo
        com.ups.mobile.android io.yuka.android
    """

    /** Publishers and product lines whose applications all belong to one family. */
    private val PREFIXES = listOf(
        "com.google.android.apps.youtube" to AppFamily.MEDIA,
        "com.google.android.apps.docs.editors" to AppFamily.UTILITIES,
        "com.microsoft.office." to AppFamily.UTILITIES,
        "com.supercell." to AppFamily.GAMES,
        "com.king." to AppFamily.GAMES,
        "com.rovio." to AppFamily.GAMES,
        "com.gameloft." to AppFamily.GAMES,
        "com.nianticlabs." to AppFamily.GAMES,
        "com.mojang." to AppFamily.GAMES,
        "com.zynga." to AppFamily.GAMES,
        "com.playrix." to AppFamily.GAMES,
        "com.outfit7." to AppFamily.GAMES,
        "com.miniclip." to AppFamily.GAMES,
        "com.ubisoft." to AppFamily.GAMES,
        "com.netmarble." to AppFamily.GAMES
    )

    private val packages: Map<String, AppFamily> = buildMap {
        fun add(names: String, family: AppFamily) =
        names.split(Regex("\\s+")).filter(String::isNotEmpty).forEach { put(it, family) }

        add(COMMUNICATION, AppFamily.COMMUNICATION)
        add(INTERNET, AppFamily.INTERNET)
        add(GAMES, AppFamily.GAMES)
        add(MEDIA, AppFamily.MEDIA)
        add(FINANCE, AppFamily.FINANCE)
        add(SMART_HOME, AppFamily.SMART_HOME)
        add(UTILITIES, AppFamily.UTILITIES)
    }

    fun familyOf(packageName: String): AppFamily? =
        packages[packageName]
        ?: PREFIXES.firstOrNull { packageName.startsWith(it.first) }?.second
}
