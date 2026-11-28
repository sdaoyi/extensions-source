import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

keiyoushi {
    name = "Bacmh"
    versionCode = 5
    contentWarning = ContentWarning.MIXED
    libVersion = "1.6"

    source {
        name = "八叉漫画"
        lang = "zh"
        baseUrl {
            mirrors(
                "https://8cmh.com",
                "https://8cmh.net",
                "https://8cmh.top",
                "https://8cmh.cc",
                "https://8cmh.xyz",
            )
        }
    }
}
