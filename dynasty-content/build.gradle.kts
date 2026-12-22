description = "DYNASTY content: data-driven goods, recipes, terrain and cultures, with validation. Pure Java, no Minecraft."

val catalog = the<org.gradle.accessors.dm.LibrariesForLibs>()

dependencies {
    "api"(project(":dynasty-core"))
    // Gson ships with Minecraft; compileOnly keeps DYNASTY from bundling a second copy.
    "compileOnly"(catalog.gson)
    "testImplementation"(catalog.gson)
}

// `./gradlew validateContent`: loads and cross-checks every shipped content file without starting the game.
val validatorRuntime = configurations.create("validatorRuntime")
dependencies { validatorRuntime(catalog.gson) }

val validateContent = tasks.register<JavaExec>("validateContent") {
    group = "verification"
    description = "Parses and cross-checks all shipped content."
    classpath = project.extensions.getByType<SourceSetContainer>()["main"].runtimeClasspath + validatorRuntime
    mainClass.set("dev.dynasty.content.ValidateContent")
}
tasks.named("check") { dependsOn(validateContent) }
