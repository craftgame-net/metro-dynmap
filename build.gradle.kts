plugins {
    kotlin("jvm") version "2.4.20"
    id("org.jlleitschuh.gradle.ktlint") version "14.2.0"
}

group = "net.craftgame"
version = providers.gradleProperty("releaseVersion").getOrElse("0.1.0-dev")

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.mikeprimm.com/")
}

dependencies {
    // The server provides the stdlib at runtime (plugin.yml `libraries`).
    compileOnly(kotlin("stdlib"))
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.74-stable")
    compileOnly("net.craftgame:api")
    compileOnly("us.dynmap:DynmapCoreAPI:3.8") { isTransitive = false }

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("net.craftgame:api")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

tasks {
    processResources {
        val props = mapOf("version" to version)
        inputs.properties(props)
        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    jar {
        archiveFileName = "Metro-Dynmap.jar"
    }

    test {
        useJUnitPlatform()
    }
}
