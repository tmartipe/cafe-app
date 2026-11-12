package mana.backend;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

/**
 * Hace cumplir la estructura por capas del backend (constitution §3):
 * controller → service → repository, nunca al revés.
 */
@AnalyzeClasses(packages = "mana.backend", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule layers = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Controller").definedBy("mana.backend.controller..")
            .layer("Service").definedBy("mana.backend.service..")
            .layer("Repository").definedBy("mana.backend.repository..")
            .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
            .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service");

    @ArchTest
    static final ArchRule controllersOnlyUseServices = noClasses()
            .that().resideInAPackage("mana.backend.controller..")
            .should().dependOnClassesThat().resideInAPackage("mana.backend.repository..")
            .because("los controllers acceden a datos solo a través de un service");

    @ArchTest
    static final ArchRule controllerNaming = classes()
            .that().resideInAPackage("mana.backend.controller..").and().areTopLevelClasses()
            .should().beAnnotatedWith(RestController.class).andShould().haveSimpleNameEndingWith("Controller");

    @ArchTest
    static final ArchRule serviceNaming = classes()
            .that().resideInAPackage("mana.backend.service..").and().areTopLevelClasses()
            .should().beAnnotatedWith(Service.class);

    @ArchTest
    static final ArchRule repositoryNaming = classes()
            .that().resideInAPackage("mana.backend.repository..").and().areTopLevelClasses()
            .should().haveSimpleNameEndingWith("Repository")
            .andShould().beAnnotatedWith(Repository.class).orShould().beInterfaces();

    @ArchTest
    static final ArchRule modelAndDtoHaveNoSpringDependencies = noClasses()
            .that().resideInAnyPackage("mana.backend.model..", "mana.backend.dto..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "mana.backend.controller..", "mana.backend.service..", "mana.backend.repository..")
            .because("model y dto son datos: no dependen de las capas que los usan");

    @ArchTest
    static final ArchRule noCycles = slices().matching("mana.backend.(*)..").should().beFreeOfCycles();
}
