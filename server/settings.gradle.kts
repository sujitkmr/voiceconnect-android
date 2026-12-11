// Standalone build for the VoiceConnect API server. It shares the pure-Kotlin business rules in
// ../core (chip ledger, call metering, age policy, content screen, moderation) with the Android app.
// Build: ../gradlew -p server test installDist
dependencyResolutionManagement {
    repositories { mavenCentral() }
}
rootProject.name = "voiceconnect-server"
