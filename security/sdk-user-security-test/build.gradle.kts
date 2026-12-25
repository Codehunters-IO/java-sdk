plugins {
    id("codehunters.java-library")
}

version = "1.0.0"
description =
    "Test-time harness: signed tokens and the organization negative cases every service runs against its own endpoint."

codehuntersPackages {
    root = "io.codehunters.security.testing"
}

dependencies {
    api("org.junit.jupiter:junit-jupiter-api")
    api("org.opentest4j:opentest4j")
    api(libs.nimbus.jose.jwt)
    // Only for OrganizationClaim.NAME, a compile-time constant inlined by javac: no Spring type
    // reaches the harness at runtime, and the service already has sdk-user-security.
    compileOnly(project(":sdk-user-security"))

    testImplementation(project(":sdk-user-security"))
    testImplementation(project(":sdk-web"))
    testImplementation("org.assertj:assertj-core")
    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation("org.springframework.boot:spring-boot-tomcat")
    testImplementation("org.springframework.boot:spring-boot-webmvc")
    testImplementation("org.springframework.boot:spring-boot-security")
    testImplementation("org.springframework.boot:spring-boot-security-oauth2-resource-server")
    testImplementation("org.springframework.boot:spring-boot-jackson")
    testImplementation("ch.qos.logback:logback-classic")
}
