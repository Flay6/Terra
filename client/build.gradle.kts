plugins {
    application
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":server"))
    implementation(libs.gdx)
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

application {
    applicationName = "terra"
    mainClass = "terra.client.core.DesktopLauncher"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}
