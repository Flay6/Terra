val javaRelease = 21

check(JavaVersion.current() >= JavaVersion.toVersion(javaRelease)) {
    "Terra braucht Java $javaRelease oder neuer, gefunden wurde Java ${JavaVersion.current()}."
}

subprojects {
    apply(plugin = "java-library")

    group = "terra"
    version = "0.2.0"

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release = javaRelease
        options.compilerArgs.add("-Xlint:all")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        testLogging {
            events("failed", "skipped")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    // Gleiche Quellen ergeben byte-gleiche JARs.
    tasks.withType<AbstractArchiveTask>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}
