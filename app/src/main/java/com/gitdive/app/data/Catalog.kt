package com.gitdive.app.data

/* =====================================================================
   Curated editorial catalog of REAL open-source Android apps that
   publish releases on GitHub (and many on F-Droid).
   Readiness is verified at runtime against the GitHub / F-Droid APIs.
   ===================================================================== */

data class CatalogApp(
    val owner: String,
    val repo: String,
    val display: String,
    val category: String,
    val keywords: List<String> = emptyList(),
    val fdroidPackage: String? = null
)

val APP_CATALOG: List<CatalogApp> = listOf(
    // Media
    CatalogApp("TeamNewPipe", "NewPipe", "NewPipe", "media", listOf("youtube", "video", "player"), "org.schabi.newpipe"),
    CatalogApp("libre-tube", "LibreTube", "LibreTube", "media", listOf("youtube", "video", "privacy"), "com.github.libretube"),
    CatalogApp("fast4x", "RiMusic", "RiMusic", "media", listOf("music", "player", "youtube music"), "it.fast4x.rimusic"),
    CatalogApp("JunkFood02", "Seal", "Seal", "media", listOf("downloader", "video", "yt-dlp"), "com.junkfood.seal"),
    CatalogApp("AntennaPod", "AntennaPod", "AntennaPod", "media", listOf("podcast", "audio"), "de.danoeh.antennapod"),

    // Privacy & security
    CatalogApp("beemdevelopment", "Aegis", "Aegis", "privacy", listOf("2fa", "totp", "authenticator"), "com.beemdevelopment.aegis"),
    CatalogApp("Kunzisoft", "KeePassDX", "KeePassDX", "privacy", listOf("password", "keepass"), "com.kunzisoft.keepass.libre"),
    CatalogApp("guardianproject", "Orbot", "Orbot", "privacy", listOf("tor", "vpn", "proxy"), "org.torproject.android"),

    // Communication
    CatalogApp("signalapp", "Signal-Android", "Signal", "communication", listOf("messenger", "sms", "privacy")),
    CatalogApp("tuskyapp", "Tusky", "Tusky", "communication", listOf("mastodon", "social"), "com.keylesspalace.tusky"),
    CatalogApp("element-hq", "element-android", "Element", "communication", listOf("matrix", "messenger", "chat"), "im.vector.app"),
    CatalogApp("Docile-Alligator", "Infinity-For-Reddit", "Infinity", "communication", listOf("reddit", "client"), "ml.docilealligator.infinityforreddit"),
    CatalogApp("LemmyNet", "jerboa", "Jerboa", "communication", listOf("lemmy", "social"), "com.jerboa"),

    // Productivity
    CatalogApp("spacecowboy", "Feeder", "Feeder", "productivity", listOf("rss", "reader", "news"), "com.nononsenseapps.feeder"),
    CatalogApp("Helium314", "HeliBoard", "HeliBoard", "productivity", listOf("keyboard", "typing"), "helium314.keyboard"),

    // Developer tools
    CatalogApp("termux", "termux-app", "Termux", "development", listOf("terminal", "shell", "cli"), "com.termux"),
    CatalogApp("RikkaApps", "Shizuku", "Shizuku", "development", listOf("adb", "developer", "shell"), "moe.shizuku.privileged.api"),
    CatalogApp("MuntashirAkon", "AppManager", "App Manager", "development", listOf("package", "manager", "apk"), "io.github.muntashirakon.AppManager"),

    // Utilities
    CatalogApp("Droid-ify", "client", "Droid-ify", "utilities", listOf("app store", "f-droid", "client"), "com.looker.droidify"),
    CatalogApp("ImranR98", "Obtainium", "Obtainium", "utilities", listOf("app store", "updates", "source"), "dev.imranr.obtainium.fdroid"),
    CatalogApp("streetcomplete", "StreetComplete", "StreetComplete", "utilities", listOf("maps", "openstreetmap", "survey"), "de.westnordost.streetcomplete")
)

fun findCatalogApp(owner: String, repo: String): CatalogApp? =
    APP_CATALOG.firstOrNull {
        it.owner.equals(owner, ignoreCase = true) && it.repo.equals(repo, ignoreCase = true)
    }

/** Editorial collections for the Library screen — real curated items. */
data class EditorialCollection(val slug: String, val categories: List<String>)

val EDITORIAL_COLLECTIONS: List<EditorialCollection> = listOf(
    EditorialCollection("privacy-essentials", listOf("privacy")),
    EditorialCollection("media-toolkit", listOf("media")),
    EditorialCollection("developer-essentials", listOf("development")),
    EditorialCollection("daily-drivers", listOf("productivity", "communication"))
)
