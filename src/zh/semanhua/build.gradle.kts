import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

keiyoushi {
    name = "Semanhua"
    versionCode = 6
    contentWarning = ContentWarning.NSFW

    source {
        name = "爱涩漫画"
        lang = "zh"
        baseUrl {
            mirrors(
                "https://www.semanhua.net",
            )
        }
    }
}
