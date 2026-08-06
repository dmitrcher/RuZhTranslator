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
    }
}

rootProject.name = "RuZhTranslator"
include(":app")
include(":core:model")
include(":core:common")
include(":domain")
include(":data")
include(":engine:translation")
include(":engine:speech")
include(":engine:vision")
include(":feature")
include(":core:testing")
