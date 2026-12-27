package com.gitdive.app.data

/* =====================================================================
   Curated editorial catalog of REAL open-source Android apps that
   publish releases on GitHub (mirrors the approved web catalog).
   Readiness is verified at runtime against the GitHub API — an item
   is only shown as READY_TO_INSTALL when a real APK asset exists.
   ===================================================================== */

data class CatalogApp(
    val owner: String,
    val repo: String,
    val display: String,
    val category: String,
    val keywords: List<String> = emptyList()
)

val APP_CATALOG: List<CatalogApp> = listOf(
    // Media
    CatalogApp("TeamNewPipe", "NewPipe", "NewPipe", "media", listOf("youtube", "video", "player")),
    CatalogApp("libre-tube", "LibreTube", "LibreTube", "media", listOf("youtube", "video", "privacy")),
    CatalogApp("fast4x", "RiMusic", "RiMusic", "media", listOf("music", "player", "youtube music")),
    CatalogApp("JunkFood02", "Seal", "Seal", "media", listOf("downloader", "video", "yt-dlp")),
    CatalogApp("AntennaPod", "AntennaPod", "AntennaPod", "media", listOf("podcast", "audio")),

    // Privacy & security
    CatalogApp("beemdevelopment", "Aegis", "Aegis", "privacy", listOf("2fa", "totp", "authenticator")),
    CatalogApp("Kunzisoft", "KeePassDX", "KeePassDX", "privacy", listOf("password", "keepass")),
    CatalogApp("guardianproject", "Orbot", "Orbot", "privacy", listOf("tor", "vpn", "proxy")),

    // Communication
    CatalogApp("signalapp", "Signal-Android", "Signal", "communication", listOf("messenger", "sms", "privacy")),
    CatalogApp("tuskyapp", "Tusky", "Tusky", "communication", listOf("mastodon", "social")),
    CatalogApp("element-hq", "element-android", "Element", "communication", listOf("matrix", "messenger", "chat")),
    CatalogApp("Docile-Alligator", "Infinity-For-Reddit", "Infinity", "communication", listOf("reddit", "client")),
    CatalogApp("LemmyNet", "jerboa", "Jerboa", "communication", listOf("lemmy", "social")),

    // Productivity
    CatalogApp("spacecowboy", "Feeder", "Feeder", "productivity", listOf("rss", "reader", "news")),
    CatalogApp("Helium314", "HeliBoard", "HeliBoard", "productivity", listOf("keyboard", "typing")),

    // Developer tools
    CatalogApp("termux", "termux-app", "Termux", "development", listOf("terminal", "shell", "cli")),
    CatalogApp("RikkaApps", "Shizuku", "Shizuku", "development", listOf("adb", "developer", "shell")),
    CatalogApp("MuntashirAkon", "AppManager", "App Manager", "development", listOf("package", "manager", "apk")),

    // Utilities
    CatalogApp("Droid-ify", "client", "Droid-ify", "utilities", listOf("app store", "f-droid", "client")),
    CatalogApp("ImranR98", "Obtainium", "Obtainium", "utilities", listOf("app store", "updates", "source")),
    CatalogApp("streetcomplete", "StreetComplete", "StreetComplete", "utilities", listOf("maps", "openstreetmap", "survey"))
)

/** Editorial collections for the Library screen — real curated items. */
data class EditorialCollection(val slug: String, val categories: List<String>)

val EDITORIAL_COLLECTIONS: List<EditorialCollection> = listOf(
    EditorialCollection("privacy-essentials", listOf("privacy")),
    EditorialCollection("media-toolkit", listOf("media")),
    EditorialCollection("developer-essentials", listOf("development")),
    EditorialCollection("daily-drivers", listOf("productivity", "communication"))
)
