description = "DYNASTY strategic simulation: continent, realms, history and economy. Pure Java, no Minecraft."

val catalog = the<org.gradle.accessors.dm.LibrariesForLibs>()

dependencies {
    "api"(project(":dynasty-core"))
    "api"(project(":dynasty-content"))
    "api"(project(":dynasty-persistence"))
    // Gson ships with Minecraft; compileOnly keeps DYNASTY from bundling a second copy.
    "compileOnly"(catalog.gson)
    "testImplementation"(catalog.gson)
}

tasks.withType<Test>().configureEach {
    // -Dgolden.update=true and -Dfixture.create=true rewrite reviewed test data; see DeterminismTest.
    listOf("golden.update", "fixture.create").forEach { key ->
        providers.systemProperty(key).orNull?.let { systemProperty(key, it) }
    }
}
