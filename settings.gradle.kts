pluginManagement {
    repositories {
        maven("https://repo.huaweicloud.com/repository/maven/") {
            content { includeModule("org.jetbrains.kotlin", "kotlin-compiler-embeddable"); includeModule("org.jetbrains.kotlin", "kotlin-reflect") }
        }
        mavenCentral()
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("androidx.*"); includeGroupByRegex("com\\.google\\.testing.*") } }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://repo.huaweicloud.com/repository/maven/") {
            content { includeModule("org.jetbrains.kotlin", "kotlin-compiler-embeddable"); includeModule("org.jetbrains.kotlin", "kotlin-reflect") }
        }
        mavenCentral()
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("androidx.*"); includeGroupByRegex("com\\.google\\.testing.*") } }
    }
}
rootProject.name = "VlogSubtitles"
include(":app")
