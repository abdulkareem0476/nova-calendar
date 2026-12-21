buildscript {
    dependencies {
        // AGP 9.5 defaults to Kotlin 2.2.10; liquid-glass is built with 2.3.21
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.21")
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
}
