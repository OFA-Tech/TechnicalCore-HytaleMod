package net.ofatech.technicalcore.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.application.component.FeatureModule;
import net.ofatech.technicalcore.application.component.ModCommand;
import net.ofatech.technicalcore.application.component.ModEventHandler;
import net.ofatech.technicalcore.application.component.ModTask;
import net.ofatech.technicalcore.domain.ports.platform.ModPlatform;

/** The layer rules from docs/architecture.md. They are the only guard, so keep them green. */
@AnalyzeClasses(packages = "net.ofatech.technicalcore", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String ROOT = "net.ofatech.technicalcore";
    private static final String DOMAIN = ROOT + ".domain..";
    private static final String API = ROOT + ".api..";
    private static final String APPLICATION = ROOT + ".application..";
    private static final String INFRASTRUCTURE = ROOT + ".infrastructure..";
    private static final String PLATFORMS = ROOT + ".infrastructure.platforms..";
    private static final String MAIN = ROOT + ".Main";
    private static final String CC_DOMAIN = "net.ofatech.controlcore.domain..";
    private static final String CC_API = "net.ofatech.controlcore.api..";
    /** ScienceCore's units, constants and formulas: pure calculations, so the application may call them. */
    private static final String SC_SCIENCE = "net.ofatech.sciencecore.domain.science..";

    private static final String BLOCKS = PLATFORMS.replace("..", "") + ".hytale.block";
    private static final String AUTO_SERVICE = "com.google.auto.service.AutoService";

    private static final List<Class<?>> COMPONENT_TYPES =
            List.of(ModCommand.class, ModEventHandler.class, FeatureModule.class, ModTask.class, ModPlatform.class);

    /** BlockVisuals writes a block state, so only our two looks may go through it. */
    @ArchTest
    static final ArchRule onlyOurTwoLooksChangeABlockState = noClasses()
            .that()
            .doNotHaveSimpleName("ShaftVisuals")
            .and()
            .doNotHaveSimpleName("HytaleBlockHost")
            .should()
            .dependOnClassesThat()
            .haveSimpleName("BlockVisuals");

    @ArchTest
    static final ArchRule domainDependsOnNothing = classes()
            .that()
            .resideInAPackage(DOMAIN)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", DOMAIN);

    @ArchTest
    static final ArchRule apiDependsOnlyOnDomain = classes()
            .that()
            .resideInAPackage(API)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", API, DOMAIN, CC_DOMAIN, CC_API);

    @ArchTest
    static final ArchRule applicationDependsOnlyOnDomainAndApi = classes()
            .that()
            .resideInAPackage(APPLICATION)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage(
                    "java..",
                    "java..",
                    API,
                    DOMAIN,
                    APPLICATION,
                    CC_DOMAIN,
                    CC_API,
                    SC_SCIENCE,
                    "com.google.auto.service..");

    @ArchTest
    static final ArchRule systemAndPersistenceDependOnlyOnDomain = classes()
            .that()
            .resideInAnyPackage(ROOT + ".infrastructure.system..", ROOT + ".infrastructure.persistence..")
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage(
                    "java..",
                    DOMAIN,
                    ROOT + ".infrastructure.system..",
                    ROOT + ".infrastructure.persistence..",
                    "com.google.gson..");

    @ArchTest
    static final ArchRule hytaleOnlyInPlatformsAndMain = noClasses()
            .that()
            .resideOutsideOfPackage(PLATFORMS)
            .and()
            .doNotHaveFullyQualifiedName(MAIN)
            .should()
            .dependOnClassesThat()
            .resideInAPackage("com.hypixel..");

    @ArchTest
    static final ArchRule nothingDependsOnPlatforms = noClasses()
            .that()
            .resideOutsideOfPackage(PLATFORMS)
            .and()
            .doNotHaveFullyQualifiedName(MAIN)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(PLATFORMS);

    @ArchTest
    static final ArchRule platformsAreIndependent =
            slices().matching(ROOT + ".infrastructure.platforms.(*)..").should().notDependOnEachOther();

    @ArchTest
    static final ArchRule modPlatformDescriptorsAreSafeToLoad = classes()
            .that()
            .implement(ModPlatform.class)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", ROOT + "..", "com.google.auto.service..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule mainOnlyDelegates = classes()
            .that()
            .haveFullyQualifiedName(MAIN)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage(
                    "java..",
                    "javax.annotation..",
                    "com.hypixel.hytale.server.core.plugin..",
                    ROOT + ".application.runtime..",
                    ROOT + ".infrastructure.platforms.hytale");

    @ArchTest
    static final ArchRule componentsAreIndexedAndInjectable =
            classes().that(areConcreteComponents()).should(beAnnotatedWithAutoServiceAndHaveOnePublicConstructor());

    @ArchTest
    static final ArchRule classesAreFinal = classes()
            .that()
            .resideInAPackage(ROOT + "..")
            .and()
            .areNotInterfaces()
            .and()
            .areNotEnums()
            .and()
            .areNotAnonymousClasses()
            .should()
            .haveModifier(JavaModifier.FINAL);

    @ArchTest
    static final ArchRule noMutableStaticState = fields().that()
            .areDeclaredInClassesThat()
            .resideInAPackage(ROOT + "..")
            .and()
            .areStatic()
            .should()
            .beFinal();

    /** Changing a block goes through ControlCore, so that claims and other mods are asked. */
    @ArchTest
    static final ArchRule onlyOneClassChangesBlocksThroughControlCore = noClasses()
            .that()
            .doNotHaveFullyQualifiedName(BLOCKS + ".HytaleBlockChanger")
            .should()
            .callMethodWhere(DescribedPredicate.describe(
                    "a ControlCore block change",
                    call -> call.getTargetOwner().getName().equals("net.ofatech.controlcore.api.BlockChangesApi")));

    /** Hytale's own ways to write a block. ShaftVisuals only changes how our own shafts look. */
    @ArchTest
    static final ArchRule nothingWritesBlocksInHytale = noClasses()
            .should()
            .callMethodWhere(
                    DescribedPredicate.describe("a Hytale method that writes a block", ArchitectureTest::writesABlock));

    /** What our blocks do an addon's can do too. The names beyond the API carry admin settings, not blocks. */
    @ArchTest
    static final ArchRule ourOwnBlocksUseOnlyWhatAnAddonHas =
            classes().that(areOurOwnBlocks()).should(useOnlyWhatAnAddonHas());

    /** A system nobody makes is never registered, so a guard would be missing without a sign. */
    @ArchTest
    static final ArchRule everyHytaleSystemIsMade = classes()
            .that()
            .areAssignableTo("com.hypixel.hytale.component.system.ISystem")
            .and()
            .doNotHaveModifier(JavaModifier.ABSTRACT)
            .should(new ArchCondition<JavaClass>("be made somewhere") {
                @Override
                public void check(JavaClass javaClass, ConditionEvents events) {
                    if (javaClass.getConstructorCallsToSelf().isEmpty()) {
                        events.add(SimpleConditionEvent.violated(javaClass, javaClass.getName() + " is never made"));
                    }
                }
            });

    private static DescribedPredicate<JavaClass> areOurOwnBlocks() {
        return DescribedPredicate.describe(
                "are our own blocks",
                javaClass -> javaClass.getName().matches(".*\\.application\\.machine\\.Own(Blocks|Rules)(\\$.*)?"));
    }

    private static ArchCondition<JavaClass> useOnlyWhatAnAddonHas() {
        Set<String> classes =
                Set.of("OwnBlocks", "OwnRules", "AddonLists", "PipeRules", "FeatureModule", "ModuleContext");
        Set<String> calls = Stream.concat(
                        Arrays.stream(TechnicalCoreApi.class.getMethods()).map(Method::getName),
                        Stream.of("pipeRules", "signalReach", "smelting"))
                .collect(Collectors.toSet());
        return new ArchCondition<>("use only what an addon has") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                javaClass.getDirectDependenciesFromSelf().forEach(dependency -> {
                    JavaClass target = dependency.getTargetClass().getBaseComponentType();
                    if (target.getPackageName().startsWith(ROOT + ".application")
                            && !classes.contains(target.getName().replaceAll(".*\\.|\\$.*", ""))) {
                        events.add(SimpleConditionEvent.violated(javaClass, dependency.getDescription()));
                    }
                });
                Stream.concat(
                                javaClass.getMethodCallsFromSelf().stream(),
                                javaClass.getMethodReferencesFromSelf().stream())
                        .filter(access ->
                                access.getTargetOwner().getSimpleName().equals("AddonLists")
                                        && !calls.contains(access.getName()))
                        .forEach(access ->
                                events.add(SimpleConditionEvent.violated(javaClass, access.getDescription())));
            }
        };
    }

    private static boolean writesABlock(JavaMethodCall call) {
        String owner = call.getTargetOwner().getName();
        String name = call.getName();
        if (!owner.startsWith("com.hypixel.")) {
            return false;
        }
        String origin = call.getOriginOwner().getSimpleName();
        if (origin.equals("BlockVisuals") && name.equals("setBlockInteractionState")
                || origin.equals("ShaftVisuals") && name.equals("setBlockAnimationSpeed")) {
            return false;
        }
        return name.matches("(set|break|place|remove|damage|replace|perform)\\w*Block\\w*")
                || owner.endsWith(".BlockSection") && name.equals("set");
    }

    private static DescribedPredicate<JavaClass> areConcreteComponents() {
        return DescribedPredicate.describe(
                "are concrete components",
                javaClass -> !javaClass.isInterface()
                        && !javaClass.getModifiers().contains(JavaModifier.ABSTRACT)
                        && COMPONENT_TYPES.stream().anyMatch(javaClass::isAssignableTo));
    }

    private static ArchCondition<JavaClass> beAnnotatedWithAutoServiceAndHaveOnePublicConstructor() {
        return new ArchCondition<>("be annotated with @AutoService and have exactly one public constructor") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                if (!javaClass.isAnnotatedWith(AUTO_SERVICE)) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass,
                            javaClass.getName() + " is not annotated with @AutoService, so it never registers"));
                }
                long publicConstructors = javaClass.getConstructors().stream()
                        .filter(c -> c.getModifiers().contains(JavaModifier.PUBLIC))
                        .count();
                if (publicConstructors != 1) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass, javaClass.getName() + " has " + publicConstructors + " public constructors"));
                }
            }
        };
    }
}
