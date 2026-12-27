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
        slug = "android",
        ar = "تطبيقات أندرويد",
        en = "Android Apps",
        appsQueries = listOf("topic:android-app stars:>80", "topic:android topic:apk stars:>50"),
        projectsQueries = listOf("topic:android stars:>2000")
    ),
    CategoryDef(
        slug = "media",
        ar = "الوسائط والموسيقى",
        en = "Media & Music",
        appsQueries = listOf(
            "topic:android topic:music stars:>150",
            "topic:android topic:video-player stars:>80",
            "topic:android topic:podcast stars:>100"
        ),
        projectsQueries = listOf("topic:music-player stars:>300", "topic:media-player stars:>300")
    ),
    CategoryDef(
        slug = "privacy",
        ar = "الخصوصية والأمان",
        en = "Privacy & Security",
        appsQueries = listOf(
            "topic:android topic:privacy stars:>100",
            "topic:android topic:2fa stars:>50",
            "topic:android topic:password-manager stars:>50"
        ),
        projectsQueries = listOf("topic:privacy stars:>400", "topic:security topic:android stars:>200")
    ),
    CategoryDef(
        slug = "communication",
        ar = "التواصل",
        en = "Communication",
        appsQueries = listOf(
            "topic:android topic:messenger stars:>100",
            "topic:android topic:mastodon stars:>50",
            "topic:android topic:reddit-client stars:>30"
        ),
        projectsQueries = listOf("topic:messenger stars:>300", "topic:federation stars:>200")
    ),
    CategoryDef(
        slug = "productivity",
        ar = "الإنتاجية",
        en = "Productivity",
        appsQueries = listOf(
            "topic:android topic:notes stars:>150",
            "topic:android topic:rss stars:>100",
            "topic:android topic:keyboard stars:>100"
        ),
        projectsQueries = listOf("topic:notes-app stars:>200", "topic:rss stars:>300")
    ),
    CategoryDef(
        slug = "development",
        ar = "التطوير وأدواته",
        en = "Developer Tools",
        appsQueries = listOf(
            "topic:android topic:terminal stars:>100",
            "topic:android topic:developer-tools stars:>50"
        ),
        projectsQueries = listOf("topic:developer-tools stars:>400", "topic:ide stars:>300")
    ),
    CategoryDef(
        slug = "utilities",
        ar = "الأدوات",
        en = "Utilities",
        appsQueries = listOf(
            "topic:android topic:file-manager stars:>100",
            "topic:android topic:launcher stars:>200",
            "topic:android topic:app-store stars:>30"
        ),
        projectsQueries = listOf("topic:file-manager stars:>300", "topic:cli stars:>1000")
    ),
    CategoryDef(
        slug = "web",
        ar = "مشاريع الويب",
        en = "Web Projects",
        appsQueries = emptyList(),
        projectsQueries = listOf("topic:web stars:>1000", "topic:webapp stars:>500")
    ),
    CategoryDef(
        slug = "games",
        ar = "الألعاب",
        en = "Games",
        appsQueries = listOf("topic:android topic:game stars:>100"),
        projectsQueries = listOf("topic:game topic:open-source stars:>300")
    ),
    CategoryDef(
        slug = "libraries",
        ar = "المكتبات والأطر",
        en = "Libraries & Frameworks",
        appsQueries = emptyList(),
        projectsQueries = listOf("topic:android-library stars:>1000", "topic:kotlin-library stars:>1500")
    )
)

/** Editorial order for the home category strip (mirrors the approved design). */
val HOME_CATEGORY_ORDER: List<String> = listOf("android", "web", "media", "libraries", "games")

fun findCategory(slug: String): CategoryDef? = CATEGORIES.firstOrNull { it.slug == slug }
