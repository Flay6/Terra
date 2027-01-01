dependencies {
    api(project(":shared"))
    implementation(libs.gson)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

// Bewusst nicht "run": Sonst würde der Aufruf im Hauptordner Spiel und Server zugleich starten.
tasks.register<JavaExec>("runServer") {
    group = "application"
    description = "Startet den Server ohne Grafik, Optionen mit --args=\"--port=47800 --seed=42\"."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "terra.server.core.ServerLauncher"
    standardInput = System.`in`
}
