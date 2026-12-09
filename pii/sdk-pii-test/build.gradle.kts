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
}
