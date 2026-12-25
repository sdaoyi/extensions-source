@file:Suppress("ktlint:standard:kdoc")

pluginManagement {
    includeBuild("gradle/build-logic")
    repositories {
        //maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public")
        maven("https://repo.huaweicloud.com/repository/maven")
        maven("https://maven.aliyun.com/repository/public")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/google-maven")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/gradle-plugins")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        google()
        // Google's Maven Central mirror, as Maven Central rate-limits shared CI runners
        if (System.getenv("CI") == "true") maven(url = "https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
        maven("https://www.jitpack.io") {
            content {
                includeGroup("com.github.tachiyomiorg")
            }
        }
    }
}

dependencyResolutionManagement {
    versionCatalogs {
        create("kei") {
            from(files("gradle/kei.versions.toml"))
        }
    }
    @Suppress("UnstableApiUsage")
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    @Suppress("UnstableApiUsage")
    repositories {
        //maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public")
        maven("https://repo.huaweicloud.com/repository/maven")
        maven("https://maven.aliyun.com/repository/public")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/google-maven")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/gradle-plugins")
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        google()
        // Google's Maven Central mirror, as Maven Central rate-limits shared CI runners
        if (System.getenv("CI") == "true") maven(url = "https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        maven("https://www.jitpack.io") {
            content {
                includeGroup("com.github.tachiyomiorg")
            }
        }
    }
}

rootProject.name = "Keiyoushi"

/**
 * Add or remove modules to load as needed for local development here.
 */
loadLanguageExtensions("zh")
// loadIndividualExtension("all", "mangadex")

/**
 * ===================================== COMMON CONFIGURATION ======================================
 */
include(":core")
include(":stub")
include(":compiler")
include(":lint-rules")

// Load all modules under /lib
File(rootDir, "lib").eachDir { include("lib:${it.name}") }

// Load all modules under /lib-multisrc
File(rootDir, "lib-multisrc").eachDir { include("lib-multisrc:${it.name}") }

/**
 * ======================================== HELPER FUNCTION ========================================
 */
fun loadAllIndividualExtensions() {
    File(rootDir, "src").eachDir { dir ->
        dir.eachDir { subdir ->
            include("src:${dir.name}:${subdir.name}")
        }
    }
}
fun loadIndividualExtension(lang: String, name: String) {
    include("src:$lang:$name")
}
fun loadLanguageExtensions(lang: String) {
    File(rootDir, "src/$lang").eachDir { subdir ->
        include("src:$lang:${subdir.name}")
    }
}

fun File.eachDir(block: (File) -> Unit) {
    val files = listFiles() ?: return
    for (file in files) {
        if (file.isDirectory && file.name != ".gradle" && file.name != "build") {
            block(file)
        }
    }
}
