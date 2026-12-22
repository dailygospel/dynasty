package dev.dynasty.strategy;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.Set;

/** dynasty-strategy must stay free of Minecraft, and give the same answer on every machine. */
@AnalyzeClasses(packages = "dev.dynasty.strategy", importOptions = ImportOption.DoNotIncludeTests.class)
class PureJavaArchitectureTest {
    @ArchTest
    static final ArchRule noMinecraft = noClasses().should().dependOnClassesThat()
            .resideInAnyPackage("net.minecraft..", "net.fabricmc..", "com.mojang..");

    /** Math's transcendental functions may differ in the last bit between CPUs; StrictMath's may not. */
    @ArchTest
    static final ArchRule strictMathOnly = noClasses().should().callMethodWhere(
            new DescribedPredicate<JavaMethodCall>("target is a platform-dependent Math function") {
                private static final Set<String> LOOSE = Set.of("sin", "cos", "tan", "asin", "acos", "atan", "atan2", "exp",
                        "log", "log10", "pow", "cbrt", "sinh", "cosh", "tanh", "hypot", "expm1", "log1p");

                @Override
                public boolean test(JavaMethodCall c) {
                    return c.getTargetOwner().isEquivalentTo(Math.class) && LOOSE.contains(c.getName());
                }
            });

    /** Unseeded randomness and wall-clock time would break "same seed, same world". */
    @ArchTest
    static final ArchRule noHiddenInputs = noClasses().should().dependOnClassesThat()
            .haveFullyQualifiedName("java.util.Random").orShould().callMethod(Math.class, "random")
            .orShould().callMethod(System.class, "currentTimeMillis").orShould().callMethod(System.class, "nanoTime");
}
