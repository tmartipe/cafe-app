pluginManagement {
    repositories {
        // Las dependencias del plugin de Spring Boot (spring-core, loader-tools, …) se publican en
        // Maven Central, no en el Gradle Plugin Portal: sin esta línea el plugin no se resuelve.
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    // Permite que Gradle descargue el JDK 21 si no está instalado.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "backend"
