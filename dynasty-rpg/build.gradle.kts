description = "DYNASTY role-playing rules: character, magic, stories, company and contracts. Pure Java, no Minecraft."

val catalog = the<org.gradle.accessors.dm.LibrariesForLibs>()

dependencies {
    "api"(project(":dynasty-core"))
    "api"(project(":dynasty-content"))
    "api"(project(":dynasty-strategy"))
    "api"(project(":dynasty-combat"))
    // Ships with Minecraft; compileOnly keeps DYNASTY from bundling a second copy.
    "compileOnly"(catalog.gson)
    "testImplementation"(catalog.gson)
    "testImplementation"(catalog.joml)
}

tasks.withType<JavaCompile>().configureEach {
    // JOML's class files are of an older format than their annotations, which is nothing we could fix.
    options.compilerArgs.add("-Xlint:-classfile")
}
