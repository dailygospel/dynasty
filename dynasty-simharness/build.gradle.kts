description = "DYNASTY simulation harness: generates worlds, runs them headless, and reports maps and balance stats."

val catalog = the<org.gradle.accessors.dm.LibrariesForLibs>()

apply(plugin = "application")

dependencies {
    "implementation"(project(":dynasty-strategy"))
    "implementation"(project(":dynasty-combat"))
    "implementation"(project(":dynasty-rpg"))
    "implementation"(catalog.gson)
    // The movements of a fight are read with it; in the game it comes with Minecraft.
    "runtimeOnly"(catalog.joml)
}

extensions.configure<JavaApplication> {
    mainClass.set("dev.dynasty.simharness.SimHarness")
    applicationDefaultJvmArgs = listOf("-Djava.awt.headless=true")
}

// Battles fought soldier by soldier, and what the resolver makes of them.
tasks.register<JavaExec>("battles") {
    group = "application"
    description = "Fights battles without the game and compares them with the resolver."
    classpath = project.extensions.getByType<SourceSetContainer>()["main"].runtimeClasspath
    mainClass.set("dev.dynasty.simharness.BattleHarness")
}

// The 50-seed, 100-year acceptance run is its own task so it can run beside the unit tests.
val soakTest = tasks.register<Test>("soakTest") {
    group = "verification"
    description = "Simulates 50 worlds for 100 years and checks invariants, balance and speed."
    val test = project.extensions.getByType<SourceSetContainer>()["test"]
    testClassesDirs = test.output.classesDirs
    classpath = test.runtimeClasspath
    useJUnitPlatform { includeTags("soak") }
    testLogging { showStandardStreams = true }
}
tasks.named<Test>("test") { useJUnitPlatform { excludeTags("soak") } }
tasks.named("check") { dependsOn(soakTest) }
tasks.withType<Test>().configureEach { systemProperty("java.awt.headless", "true") }
