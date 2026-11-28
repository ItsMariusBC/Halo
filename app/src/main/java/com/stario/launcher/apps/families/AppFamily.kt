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

/**
 * The broad families every application is sorted into.
 *
 * @property id stable number the category identifier is derived from. [GAMES] keeps the value
 * of `ApplicationInfo.CATEGORY_GAME` so the games category survives the move to families.
 */
enum class AppFamily(val id: Int) {
    /** Messaging, e-mail, calls, contacts and social networks. */
    COMMUNICATION(id = 100),

    /** Online services: browsers, assistants, shopping, food, travel, news, cloud storage. */
    INTERNET(id = 101),

    GAMES(id = 0),

    /** Music, video, photos, camera, reading and creative tools. */
    MEDIA(id = 102),

    /** Banks, payments, wallets, investing and insurance. */
    FINANCE(id = 104),

    /** Connected devices of the home: lights, speakers, cameras, hubs. */
    SMART_HOME(id = 105),

    /** Tools and personal admin: system, office, health, maps, and anything unrecognised. */
    UTILITIES(id = 103)
}

/** What the system knows about an application, gathered once when it is loaded. */
data class AppSignals(
    val packageName: String,
    val label: String,
    /** `ApplicationInfo.category`, or [CATEGORY_UNDEFINED] when the app declares none. */
    val declaredCategory: Int = CATEGORY_UNDEFINED,
    /** `ApplicationInfo.FLAG_IS_GAME`. */
    val isGame: Boolean = false,
    val capabilities: Set<Capability> = emptySet()
) {
    companion object {
        // Mirror of the ApplicationInfo.CATEGORY_* constants
        const val CATEGORY_UNDEFINED = -1
        const val CATEGORY_GAME = 0
        const val CATEGORY_AUDIO = 1
        const val CATEGORY_VIDEO = 2
        const val CATEGORY_IMAGE = 3
        const val CATEGORY_SOCIAL = 4
        const val CATEGORY_NEWS = 5
        const val CATEGORY_MAPS = 6
        const val CATEGORY_PRODUCTIVITY = 7
        const val CATEGORY_ACCESSIBILITY = 8
    }
}

/** A system role an application can fill, found by asking who handles a standard intent. */
enum class Capability(val family: AppFamily) {
    DIALER(AppFamily.COMMUNICATION),
    MESSAGING(AppFamily.COMMUNICATION),
    EMAIL(AppFamily.COMMUNICATION),
    CONTACTS(AppFamily.COMMUNICATION),
    BROWSER(AppFamily.INTERNET),
    CAMERA(AppFamily.MEDIA),
    GALLERY(AppFamily.MEDIA),
    MUSIC(AppFamily.MEDIA),
    MAPS(AppFamily.UTILITIES),
    CALCULATOR(AppFamily.UTILITIES),
    CALENDAR(AppFamily.UTILITIES),
    FILES(AppFamily.UTILITIES)
}
