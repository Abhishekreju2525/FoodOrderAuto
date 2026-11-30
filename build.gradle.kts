plugins {
    // AGP 9 has built-in Kotlin support, so org.jetbrains.kotlin.android is no longer applied.
    // AppFunctions (Gemini integration) needs AGP 9.1+ and compileSdk 37+.
    // Pinned to 9.4.1: the newest AGP the installed Android Studio supports.
    id("com.android.application") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("com.google.devtools.ksp") version "2.3.14" apply false
}
