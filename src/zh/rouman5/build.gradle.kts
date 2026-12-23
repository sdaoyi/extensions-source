import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

keiyoushi {
    name = "Rouman5"
    versionCode = 6
    contentWarning = ContentWarning.MIXED

    source {
        name = "肉漫屋"
        lang = "zh"
        baseUrl {
            mirrors(
                "https://rman8.com",
            )
        }
    }
}
