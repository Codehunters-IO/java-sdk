plugins {
    id("codehunters.java-library")
}

version = "1.0.0"
description = "Runtime scrubbing of document values from spans, logs and outbox events."

codehuntersPackages {
    root = "io.codehunters.pii"
}

dependencies {
    // Every channel is optional: each piece activates only when the service already has its stack.
    compileOnly("io.micrometer:micrometer-tracing")
    compileOnly("io.micrometer:micrometer-tracing-bridge-otel")
    compileOnly("io.opentelemetry:opentelemetry-api")
    compileOnly("org.springframework.boot:spring-boot")
    compileOnly("org.springframework:spring-context")
    compileOnly("ch.qos.logback:logback-classic")
    compileOnly("tools.jackson.core:jackson-databind")
    compileOnly("org.slf4j:slf4j-api")

    testImplementation("io.micrometer:micrometer-tracing")
    testImplementation("io.micrometer:micrometer-tracing-bridge-otel")
    testImplementation("io.opentelemetry:opentelemetry-api")
    testImplementation("io.opentelemetry:opentelemetry-sdk")
    testImplementation("org.springframework.boot:spring-boot")
    testImplementation("org.springframework.boot:spring-boot-autoconfigure")
    testImplementation("org.springframework:spring-context")
    testImplementation("ch.qos.logback:logback-classic")
    testImplementation("tools.jackson.core:jackson-databind")
    testImplementation("org.slf4j:slf4j-api")
    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation("org.assertj:assertj-core")
    testImplementation("org.mockito:mockito-core")

    // Sample service (test scope only): proves the three channels end to end with sdk-pii-test.
    testImplementation(project(":sdk-pii-test"))
    testImplementation(project(":sdk-event-messaging-jdbc"))
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    testImplementation("org.springframework.boot:spring-boot-jackson")
    testImplementation("org.springframework.boot:spring-boot-micrometer-tracing-opentelemetry")
    testImplementation("org.springframework.boot:spring-boot-micrometer-tracing-test")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testRuntimeOnly("org.postgresql:postgresql")
}
