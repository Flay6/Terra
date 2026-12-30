dependencies {
    implementation(libs.gson)
    implementation(libs.netty.transport)
    implementation(libs.netty.codec)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}
