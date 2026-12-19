plugins {
    kotlin("multiplatform") version "2.4.0"
}

repositories {
    mavenCentral()
}

kotlin {
    linuxX64("linuxX64") {
        binaries {
            executable {
                baseName = "lang-svg-gen"
                entryPoint = "main" 
                freeCompilerArgs += listOf("-opt-in=kotlinx.cinterop.ExperimentalForeignApi")
            }
        }
    }
}
