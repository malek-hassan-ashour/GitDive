package com.gitdive.app.data

/* =====================================================================
   Unified categories taxonomy — data-driven, never guessed from
   random keywords (mirrors the approved web taxonomy).
   ===================================================================== */

data class CategoryDef(
    val slug: String,
    /** Arabic label. */
    val ar: String,
    /** English label. */
    val en: String,
    /** GitHub search queries per content type. */
    val appsQueries: List<String>,
    val projectsQueries: List<String>
)

val CATEGORIES: List<CategoryDef> = listOf(
    CategoryDef(
        slug = "all",
        ar = "جميع التطبيقات",
        en = "All Apps",
        appsQueries = listOf(
            "topic:android-app OR topic:android OR topic:flutter",
            "topic:react-native OR topic:desktop-app"
        ),
        projectsQueries = listOf("topic:open-source OR topic:app")
    ),
    CategoryDef(
        slug = "android",
        ar = "تطبيقات أندرويد",
        en = "Android Apps",
        appsQueries = listOf("topic:android-app", "topic:android topic:apk", "topic:android"),
        projectsQueries = listOf("topic:android")
    ),
    CategoryDef(
        slug = "crossplatform",
        ar = "متعدد المنصات",
        en = "Cross-platform",
        appsQueries = listOf("topic:flutter", "topic:react-native", "topic:kotlin-multiplatform"),
        projectsQueries = listOf("topic:flutter OR topic:react-native OR topic:kmp")
    ),
    CategoryDef(
        slug = "desktop",
        ar = "سطح المكتب",
        en = "Desktop Apps",
        appsQueries = listOf("topic:desktop-app", "topic:electron OR topic:tauri"),
        projectsQueries = listOf("topic:desktop-app OR topic:electron OR topic:tauri")
    ),
    CategoryDef(
        slug = "media",
        ar = "الوسائط والموسيقى",
        en = "Media & Music",
        appsQueries = listOf(
            "topic:music-player OR topic:video-player OR topic:podcast",
            "topic:media android OR flutter"
        ),
        projectsQueries = listOf("topic:music-player OR topic:media-player")
    ),
    CategoryDef(
        slug = "privacy",
        ar = "الخصوصية والأمان",
        en = "Privacy & Security",
        appsQueries = listOf(
            "topic:privacy OR topic:2fa OR topic:password-manager",
            "topic:security topic:android"
        ),
        projectsQueries = listOf("topic:privacy OR topic:security")
    ),
    CategoryDef(
        slug = "communication",
        ar = "التواصل",
        en = "Communication",
        appsQueries = listOf(
            "topic:messenger OR topic:chat-app OR topic:mastodon",
            "topic:reddit-client OR topic:federation"
        ),
        projectsQueries = listOf("topic:messenger OR topic:federation")
    ),
    CategoryDef(
        slug = "productivity",
        ar = "الإنتاجية",
        en = "Productivity",
        appsQueries = listOf(
            "topic:notes-app OR topic:todo-app OR topic:rss",
            "topic:keyboard OR topic:productivity"
        ),
        projectsQueries = listOf("topic:notes-app OR topic:rss OR topic:productivity")
    ),
    CategoryDef(
        slug = "development",
        ar = "التطوير وأدواته",
        en = "Developer Tools",
        appsQueries = listOf(
            "topic:terminal OR topic:developer-tools",
            "topic:ide OR topic:code-editor"
        ),
        projectsQueries = listOf("topic:developer-tools OR topic:ide")
    ),
    CategoryDef(
        slug = "utilities",
        ar = "الأدوات",
        en = "Utilities",
        appsQueries = listOf(
            "topic:file-manager OR topic:launcher OR topic:app-store",
            "topic:utilities"
        ),
        projectsQueries = listOf("topic:file-manager OR topic:cli OR topic:utilities")
    ),
    CategoryDef(
        slug = "web",
        ar = "مشاريع الويب",
        en = "Web Projects",
        appsQueries = listOf("topic:pwa OR topic:webapp"),
        projectsQueries = listOf("topic:web OR topic:webapp")
    ),
    CategoryDef(
        slug = "games",
        ar = "الألعاب",
        en = "Games",
        appsQueries = listOf("topic:game OR topic:mobile-game"),
        projectsQueries = listOf("topic:game topic:open-source")
    ),
    CategoryDef(
        slug = "libraries",
        ar = "المكتبات والأطر",
        en = "Libraries & Frameworks",
        appsQueries = emptyList(),
        projectsQueries = listOf("topic:android-library OR topic:kotlin-library OR topic:library")
    )
)

/** Editorial order for the home category strip (mirrors the approved design). */
val HOME_CATEGORY_ORDER: List<String> = listOf("all", "android", "crossplatform", "desktop", "media", "games")

fun findCategory(slug: String): CategoryDef? = CATEGORIES.firstOrNull { it.slug == slug }
