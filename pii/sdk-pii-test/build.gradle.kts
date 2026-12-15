plugins {
    id("codehunters.java-library")
}

version = "1.0.0"
description = "Test-time checks that no document value leaks through toString, logs, spans or the outbox."

codehuntersPackages {
    root = "io.codehunters.pii.testing"
}

dependencies {
    api(libs.archunit.junit5)
    api("org.junit.jupiter:junit-jupiter-api")
    api("org.opentest4j:opentest4j")

    // Each channel helper needs its stack only when used: the service already has it.
    compileOnly("org.slf4j:slf4j-api")
    compileOnly("ch.qos.logback:logback-classic")
    compileOnly("io.micrometer:micrometer-tracing")
    compileOnly("io.opentelemetry:opentelemetry-sdk")
    compileOnly("io.opentelemetry:opentelemetry-sdk-trace")
    compileOnly("org.springframework:spring-jdbc")

    testImplementation("org.slf4j:slf4j-api")
    testImplementation("ch.qos.logback:logback-classic")
    testImplementation("io.micrometer:micrometer-tracing")
    testImplementation("io.opentelemetry:opentelemetry-sdk")
    testImplementation("io.opentelemetry:opentelemetry-sdk-trace")
    testImplementation("org.springframework:spring-jdbc")
    testImplementation("org.mockito:mockito-core")
    // The outbox meta-test loads the reference DDL shipped in the jdbc module's resources.
    testImplementation(project(":sdk-event-messaging-jdbc"))
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testRuntimeOnly("org.postgresql:postgresql")
}
