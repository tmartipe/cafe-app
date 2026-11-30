import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    java
    id("org.springframework.boot") version "4.1.2"
}

group = "mana"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

val archunitVersion = "1.5.1"
val springModulithVersion = "2.1.2"
val bouncyCastleVersion = "1.87"

dependencies {
    // BOM: versiones gestionadas por Spring Boot (sin el plugin dependency-management).
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    implementation(platform("org.springframework.modulith:spring-modulith-bom:$springModulithVersion"))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("com.nimbusds:nimbus-jose-jwt") // claves RSA de los JWT (versión del BOM de Boot)
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    // Registro de publicaciones de eventos de dominio (constitution §3): no se pierden si el listener falla.
    implementation("org.springframework.modulith:spring-modulith-starter-jdbc")
    // Argon2id para contraseñas (AUTH-NF2): Argon2PasswordEncoder usa BouncyCastle.
    implementation("org.bouncycastle:bcprov-jdk18on:$bouncyCastleVersion")

    runtimeOnly("org.postgresql:postgresql")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("com.tngtech.archunit:archunit-junit5:$archunitVersion")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.awaitility:awaitility")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// Levanta el backend con el perfil `local` (claves de desarrollo, Mailpit, primer ADMIN y BFF_API_KEY de prueba).
// Uso: ./gradlew bootRunLocal (necesita `docker compose up -d` en la raíz).
tasks.register<org.springframework.boot.gradle.tasks.run.BootRun>("bootRunLocal") {
    group = "application"
    description = "Corre el backend con el perfil de Spring 'local'."
    val bootRun = tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun").get()
    mainClass.set(bootRun.mainClass)
    classpath = bootRun.classpath
    systemProperty("spring.profiles.active", "local")
}
