plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    application
}

group = "com.voiceconnect"
version = "1.1.0"

kotlin { jvmToolchain(21) }

sourceSets {
    main {
        kotlin.srcDir("../core/src/main/kotlin")
        resources.srcDir(layout.buildDirectory.dir("generated/site"))
    }
}

// Public legal and account-deletion pages are served by the API from docs/site.
val copySite by tasks.registering(Copy::class) {
    from("../docs/site")
    into(layout.buildDirectory.dir("generated/site/site"))
}
tasks.named("processResources") { dependsOn(copySite) }

val ktor = "3.6.2"

dependencies {
    implementation("io.ktor:ktor-server-core-jvm:$ktor")
    implementation("io.ktor:ktor-server-netty-jvm:$ktor")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:$ktor")
    implementation("io.ktor:ktor-server-status-pages-jvm:$ktor")
    implementation("io.ktor:ktor-server-forwarded-header-jvm:$ktor")
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:$ktor")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.h2database:h2:2.5.252")
    implementation("io.agora:authentication:2.1.3")
    implementation("ch.qos.logback:logback-classic:1.6.8")

    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host-jvm:$ktor")
    testImplementation("io.ktor:ktor-client-content-negotiation-jvm:$ktor")
}

application {
    mainClass.set("com.voiceconnect.server.MainKt")
}

tasks.test { useJUnitPlatform() }
