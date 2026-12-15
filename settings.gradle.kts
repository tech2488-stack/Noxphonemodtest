pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
        // Maven Central's mirror first: Central itself often answers CI with "429 Too Many Requests"
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "Maven Central mirror" }
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    // One source tree for every Minecraft version: https://stonecutter.kikugie.dev
    id("dev.kikugie.stonecutter") version "0.10.1"
    // Applies fabric-loom on unobfuscated Minecraft (26.x) and fabric-loom-remap on 1.21.11 (https://codeberg.org/KikuGie/loom-back-compat)
    id("dev.kikugie.loom-back-compat") version "0.4.3"
    // Lets Gradle download a missing Java 21 or 25 toolchain
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

stonecutter {
    create(rootProject) {
        // One node per Minecraft version and loader, in versions/<minecraft>-<loader>, built by build.<loader>.gradle.
        // NeoForge joins later as "<minecraft>-neoforge" nodes with a build.neoforge.gradle.
        fun mc(version: String, vararg loaders: String) {
            for (loader in loaders) version("$version-$loader", version).buildscript("build.$loader.gradle")
        }
        mc("1.21.11", "fabric")
        mc("26.2", "fabric")
        mc("26.3", "fabric")
        mc("26.4", "fabric")
        // The committed sources are the 1.21.11 ones; the other versions live in //? comments.
        vcsVersion = "1.21.11-fabric"
    }
}

rootProject.name = "noxphone-fork"

// The relay server the phones connect to (relay/README.md); not a Minecraft version node
include("relay")
