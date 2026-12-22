description = "DYNASTY combat: fighters, weapons, hit detection and fighting brains. Pure Java, no Minecraft."

val catalog = the<org.gradle.accessors.dm.LibrariesForLibs>()

dependencies {
    "api"(project(":dynasty-core"))
    // Both ship with Minecraft; compileOnly keeps DYNASTY from bundling second copies.
    "compileOnly"(catalog.gson)
    "compileOnly"(catalog.joml)
    "testImplementation"(catalog.gson)
    "testImplementation"(catalog.joml)
}

tasks.withType<JavaCompile>().configureEach {
    // JOML's class files are of an older format than their annotations, which is nothing we could fix.
    options.compilerArgs.add("-Xlint:-classfile")
}
