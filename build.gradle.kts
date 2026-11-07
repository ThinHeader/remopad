plugins {
    // AGP 9.5 is the current stable plugin that can compile API 37.
    // Built-in Kotlin in this AGP release is 2.2.10. The Compose compiler
    // plugin has to be that same Kotlin version.
    id("com.android.application") version "9.5.1" apply false
    id("org.jetbrains.kotlin.jvm") version "2.2.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}
