package dev.dynasty.terrain;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** dynasty-terrain must stay free of Minecraft and Fabric. */
@AnalyzeClasses(packages = "dev.dynasty.terrain", importOptions = ImportOption.DoNotIncludeTests.class)
class PureJavaArchitectureTest {
    @ArchTest
    static final ArchRule noMinecraft = noClasses().should().dependOnClassesThat()
            .resideInAnyPackage("net.minecraft..", "net.fabricmc..", "com.mojang..");
}
