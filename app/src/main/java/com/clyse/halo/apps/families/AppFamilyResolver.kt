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

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import com.clyse.halo.utils.Utils
import java.util.UUID

/**
 * Reads the signals of installed applications from the system and turns them into families.
 * It queries the package manager, so it is best used off the main thread.
 */
class AppFamilyResolver(private val packageManager: PackageManager) {
    @Volatile
    private var handlers: Map<Capability, Set<String>>? = null

    fun familyOf(info: ApplicationInfo, label: String): AppFamily =
        AppClassifier.classify(
            AppSignals(
                packageName = info.packageName,
                label = label,
                declaredCategory = info.category,
                isGame = info.flags and ApplicationInfo.FLAG_IS_GAME != 0,
                capabilities = capabilitiesOf(info.packageName)
            )
        )

    /** Forgets which applications fill which role, after one was installed or removed. */
    fun invalidate() {
        handlers = null
    }

    private fun capabilitiesOf(packageName: String): Set<Capability> {
        val current = handlers ?: Capability.entries
            .associateWith(::packagesHandling)
            .also { handlers = it }

        return current.filterValues { packageName in it }.keys
    }

    private fun packagesHandling(capability: Capability): Set<String> =
        packageManager
            .queryIntentActivities(capability.intent(), PackageManager.MATCH_ALL)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()

    private fun Capability.intent(): Intent = when (this) {
        Capability.DIALER -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:0"))
        Capability.MESSAGING -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:0"))
        // Not "mailto:", which applications also handle just to offer a support address
        Capability.EMAIL -> launcherFor(Intent.CATEGORY_APP_EMAIL)
        Capability.CONTACTS -> launcherFor(Intent.CATEGORY_APP_CONTACTS)
        Capability.BROWSER -> Intent(Intent.ACTION_VIEW, Uri.parse("http://example.invalid/"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        Capability.CAMERA -> Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        Capability.GALLERY -> launcherFor(Intent.CATEGORY_APP_GALLERY)
        Capability.MUSIC -> launcherFor(Intent.CATEGORY_APP_MUSIC)
        Capability.MAPS -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))
        Capability.CALCULATOR -> launcherFor(Intent.CATEGORY_APP_CALCULATOR)
        Capability.CALENDAR -> launcherFor(Intent.CATEGORY_APP_CALENDAR)
        Capability.FILES -> launcherFor(Intent.CATEGORY_APP_FILES)
    }

    private fun launcherFor(category: String) = Intent(Intent.ACTION_MAIN).addCategory(category)

    companion object {
        // Categories applications used to be sorted into, from ApplicationInfo.CATEGORY_*
        // and the launcher's own additions, mapped to the family that replaces them
        private val LEGACY_CATEGORIES = mapOf(
            1 to AppFamily.MEDIA, // audio
            2 to AppFamily.MEDIA, // video
            3 to AppFamily.MEDIA, // images
            4 to AppFamily.COMMUNICATION, // social
            5 to AppFamily.INTERNET, // news
            6 to AppFamily.UTILITIES, // maps
            7 to AppFamily.UTILITIES, // productivity
            8 to AppFamily.UTILITIES, // accessibility
            9 to AppFamily.FINANCE, // finance
            10 to AppFamily.UTILITIES, // health
            11 to AppFamily.UTILITIES, // personalization
            12 to AppFamily.UTILITIES // sports
        )
        private const val LEGACY_UNSORTED = -1

        @JvmStatic
        fun identifierOf(family: AppFamily): UUID = Utils.intToUUID(family.id)

        /** Position of a family among the categories when the user has not ordered them. */
        @JvmStatic
        fun defaultRank(identifier: UUID): Int =
            AppFamily.entries.indexOfFirst { identifierOf(it) == identifier }
                .takeIf { it >= 0 } ?: AppFamily.entries.size

        /**
         * Translates the identifier of a category that no longer exists.
         *
         * @return the family replacing it, the same identifier when it is still valid, or
         * `null` when the application should simply be classified again
         */
        @JvmStatic
        fun migrate(identifier: UUID): UUID? {
            if (identifier == Utils.intToUUID(LEGACY_UNSORTED)) {
                return null
            }

            val family = LEGACY_CATEGORIES.entries
                .firstOrNull { Utils.intToUUID(it.key) == identifier }?.value

            return family?.let(::identifierOf) ?: identifier
        }
    }
}
