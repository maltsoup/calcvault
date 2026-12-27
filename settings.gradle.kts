pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // VirtualApp's legacy Xposed/relinker artifacts live only on JCenter; this mirror
        // still serves them. Restrict it to those groups so all other deps come from Google/Maven Central.
        maven {
            url = uri("https://maven.aliyun.com/repository/public")
            content {
                includeGroupByRegex("me\\.weishu.*")
                includeGroupByRegex("com\\.getkeepsafe\\.relinker.*")
            }
        }
    }
}

rootProject.name = "CalcVault"
include(":app")
include(":virtualapp")
