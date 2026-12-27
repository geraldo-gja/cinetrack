import org.springframework.boot.gradle.plugin.SpringBootPlugin

buildscript {
    dependencies {
        constraints {
            classpath("org.apache.commons:commons-lang3:3.22.0") {
                because("Avoid GHSA-j288-q9x7-2f5v in the Spring Boot plugin classpath")
            }
        }
    }
}

plugins {
    java
    id("org.springframework.boot") version "4.2.1"
}

group = "io.github.geraldogja"
version = "0.1.0-SNAPSHOT"
description = "Movie and TV tracking API"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    runtimeOnly("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql:13.15.0")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.skyscreamer:jsonassert")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

dependencyLocking {
    lockAllConfigurations()
}

tasks.test {
    useJUnitPlatform()
}
