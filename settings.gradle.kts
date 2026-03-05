import java.util.Properties

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

val localProps = Properties().apply {
    val f = file("local.properties")
    if (f.exists()) load(f.inputStream())
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://maven.pkg.github.com/hammerheadnav/karoo-ext")
            credentials {
                username = localProps.getProperty("gpr.user")
                    ?: providers.gradleProperty("gpr.user").getOrElse("")
                password = localProps.getProperty("gpr.key")
                    ?: providers.gradleProperty("gpr.key").getOrElse("")
            }
        }
    }
}

rootProject.name = "karoo-buienradar"
include(":app")
