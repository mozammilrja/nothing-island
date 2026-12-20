pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "NothingIsland"

include(":app")
include(":core:model")
include(":core:engine")
include(":core:data")
include(":core:designsystem")
include(":core:overlay")
include(":integrations")
include(":feature:timer")
include(":feature:fitness")
include(":uitest")
