package dev.abacus.architecture;

import static com.tngtech.archunit.core.domain.JavaCall.Predicates.target;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.name;
import static com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.math.BigDecimal;

/**
 * The layer rules of CLAUDE.md §2, checked on every build. A failure here means a dependency
 * points the wrong way: move the code, do not relax the rule.
 */
@AnalyzeClasses(packages = "dev.abacus", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String DOMAIN = "dev.abacus.domain..";
    private static final String APPLICATION = "dev.abacus.application..";
    private static final String INFRASTRUCTURE = "dev.abacus.infrastructure..";
    private static final String API = "dev.abacus.api..";

    /** R1–R3: dependencies point inwards, towards the domain. */
    @ArchTest
    static final ArchRule layers = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .withOptionalLayers(true)
            .layer("Domain")
            .definedBy(DOMAIN)
            .layer("Application")
            .definedBy(APPLICATION)
            .layer("Infrastructure")
            .definedBy(INFRASTRUCTURE)
            .layer("Api")
            .definedBy(API)
            .whereLayer("Api")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Infrastructure")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Application")
            .mayOnlyBeAccessedByLayers("Infrastructure", "Api")
            .whereLayer("Domain")
            .mayOnlyBeAccessedByLayers("Application", "Infrastructure", "Api");

    /** R1: the domain is plain Java. */
    @ArchTest
    static final ArchRule domain_depends_only_on_the_jdk = classes()
            .that()
            .resideInAPackage(DOMAIN)
            .should()
            .onlyDependOnClassesThat()
            .resideInAnyPackage("java..", DOMAIN)
            .allowEmptyShould(true);

    /** R2: use cases know nothing about HTTP or JPA. */
    @ArchTest
    static final ArchRule application_is_free_of_web_and_persistence = noClasses()
            .that()
            .resideInAPackage(APPLICATION)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework.web..", "jakarta.persistence..", "org.springframework.data..")
            .allowEmptyShould(true);

    /** R4: the domain receives the time; it never reads the clock. */
    @ArchTest
    static final ArchRule domain_never_reads_the_clock = noClasses()
            .that()
            .resideInAPackage(DOMAIN)
            .should()
            .callMethodWhere(target(name("now")).and(target(owner(resideInAPackage("java.time")))))
            .orShould()
            .callMethod(System.class, "currentTimeMillis")
            .orShould()
            .dependOnClassesThat()
            .haveFullyQualifiedName("java.time.Clock")
            .allowEmptyShould(true);

    /** R5: no floating point money anywhere. */
    @ArchTest
    static final ArchRule no_floating_point_fields = noFields()
            .should()
            .haveRawType(double.class)
            .orShould()
            .haveRawType(float.class)
            .orShould()
            .haveRawType(Double.class)
            .orShould()
            .haveRawType(Float.class)
            .allowEmptyShould(true);

    /** R5: decimal arithmetic lives inside Money, which parses and formats amounts at the edges. */
    @ArchTest
    static final ArchRule big_decimal_only_inside_money = noClasses()
            .that()
            .doNotHaveFullyQualifiedName("dev.abacus.domain.Money")
            .should()
            .dependOnClassesThat()
            .areAssignableTo(BigDecimal.class);
}
