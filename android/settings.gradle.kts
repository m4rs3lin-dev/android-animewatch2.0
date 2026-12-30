pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "AnimeMars"
include(":core", ":source-anilibria", ":source-animevost", ":source-kodik", ":app")
