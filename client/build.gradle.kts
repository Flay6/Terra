import java.io.IOException
import java.net.Socket
import java.util.concurrent.TimeUnit

plugins {
    application
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":server"))
    implementation(libs.gdx)
    implementation(libs.gson)
    implementation(libs.gdx.lwjgl3)
    runtimeOnly(variantOf(libs.gdx.platform) { classifier("natives-desktop") })

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

sourceSets.main {
    resources.srcDir(rootProject.file("assets"))
}

tasks.processResources {
    exclude("ASSETS.md")
}

// Zeichnet die PNG-Dateien in assets/sprites. Gehört nicht zum Spiel, sondern nur zum Projekt.
val art: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath
}

tasks.register<JavaExec>("generateArt") {
    group = "application"
    description = "Erzeugt alle Grafiken in assets/sprites neu und überschreibt dabei eigene Änderungen."
    classpath = art.runtimeClasspath
    mainClass = "terra.client.art.ArtGenerator"
    systemProperty("java.awt.headless", "true")
    args(rootProject.file("assets/sprites").path)
}

tasks.register<JavaExec>("benchmark") {
    group = "application"
    description = "Misst die Grafikleistung und speichert Bilder aller Szenen in client/build/benchmark."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = application.mainClass
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    args("--benchmark=" + layout.buildDirectory.dir("benchmark").get().asFile.path, "--seed=42")
}

application {
    applicationName = "terra"
    mainClass = "terra.client.core.DesktopLauncher"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

tasks.register("runCoop") {
    group = "application"
    description = "Startet lokal einen Server und zwei Clients in Fenstern nebeneinander."
    val classpath = sourceSets.main.get().runtimeClasspath
    val logs = layout.buildDirectory.dir("coop")
    inputs.files(classpath)
    outputs.upToDateWhen { false }
    doLast {
        val port = 47810
        val java = File(System.getProperty("java.home"), "bin/java").path
        val logDirectory = logs.get().asFile.apply { mkdirs() }

        fun start(name: String, vararg command: String): Process =
            ProcessBuilder(java, "--enable-native-access=ALL-UNNAMED", "-cp", classpath.asPath, *command)
                .redirectErrorStream(true)
                .redirectOutput(File(logDirectory, "$name.log"))
                .start()

        fun isListening(): Boolean = try {
            Socket("127.0.0.1", port).close()
            true
        } catch (e: IOException) {
            false
        }

        check(!isListening()) { "Port $port ist schon belegt. Läuft runCoop bereits?" }
        val processes = mutableListOf<Process>()
        try {
            val server = start("server", "terra.server.core.ServerLauncher", "--port=$port", "--seed=42",
                "--home=$logDirectory/server", "--world=coop")
            processes += server
            val deadline = System.nanoTime() + 20_000_000_000L
            while (!isListening()) {
                check(server.isAlive && System.nanoTime() < deadline) { "Server startet nicht, siehe $logDirectory" }
                Thread.sleep(100)
            }
            val launcher = "terra.client.core.DesktopLauncher"
            val clients = listOf(
                start("client1", launcher, "--join=127.0.0.1:$port", "--name=Anna", "--home=$logDirectory/anna",
                    "--window=640x360+20+60"),
                start("client2", launcher, "--join=127.0.0.1:$port", "--name=Ben", "--home=$logDirectory/ben",
                    "--window=640x360+680+60"))
            processes += clients
            clients.forEach { it.waitFor() }
            // Erst nach "stop" ist alles gespeichert.
            server.outputStream.bufferedWriter().use { it.write("stop\n") }
            server.waitFor(10, TimeUnit.SECONDS)
        } finally {
            processes.forEach { it.destroy() }
        }
    }
}
