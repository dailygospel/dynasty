description = "DYNASTY terrain: turns a continent map into block-level land, roads and settlement plans. Pure Java, no Minecraft."

val catalog = the<org.gradle.accessors.dm.LibrariesForLibs>()

dependencies {
    "api"(project(":dynasty-strategy"))
    "compileOnly"(catalog.gson)
    "testImplementation"(catalog.gson)
}
