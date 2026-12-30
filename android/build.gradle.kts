plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
}

// Позволяет вынести артефакты сборки за пределы проекта.
System.getenv("ANIMEMARS_BUILD_DIR")?.let { root ->
    allprojects { layout.buildDirectory.set(file("$root/${project.name}")) }
}
