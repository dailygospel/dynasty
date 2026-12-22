description = "DYNASTY persistence: versioned, crash-resistant campaign saves. Pure Java, no Minecraft."

val catalog = the<org.gradle.accessors.dm.LibrariesForLibs>()

dependencies {
    // Gson ships with Minecraft; compileOnly keeps DYNASTY from bundling a second copy.
    "compileOnly"(catalog.gson)
    "testImplementation"(catalog.gson)
    "api"(project(":dynasty-core"))
}
