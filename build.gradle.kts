plugins {
    base
    alias(libs.plugins.fabric.loom) apply false
}

allprojects {
    group = "dev.dynasty"
    version = "1.0.0-rc.1"
}

val catalog = the<org.gradle.accessors.dm.LibrariesForLibs>()

// Conventions for pure-Java modules.
configure(listOf("core", "persistence", "content", "strategy", "terrain", "combat", "rpg", "simharness").map { project(":dynasty-$it") }) {
    apply(plugin = "java-library")

    repositories { mavenCentral() }

    extensions.configure<JavaPluginExtension> {
        toolchain { languageVersion.set(JavaLanguageVersion.of(catalog.versions.java.get().toInt())) }
        withSourcesJar()
        withJavadocJar()
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(catalog.versions.java.get().toInt())
        options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    }

    tasks.withType<Javadoc>().configureEach {
        (options as StandardJavadocDocletOptions).addBooleanOption("Xdoclint:all,-missing", true)
    }

    dependencies {
        "testImplementation"(platform(catalog.junit.bom))
        "testImplementation"(catalog.junit.jupiter)
        "testImplementation"(catalog.jqwik)
        "testImplementation"(catalog.archunit)
        "testRuntimeOnly"(catalog.junit.launcher)
    }

    tasks.withType<Test>().configureEach {
        // Ten continents at once are more than the half gigabyte a test gets by itself.
        maxHeapSize = "1g"
        useJUnitPlatform { includeEngines("junit-jupiter", "jqwik", "archunit") }
        testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    }
}
