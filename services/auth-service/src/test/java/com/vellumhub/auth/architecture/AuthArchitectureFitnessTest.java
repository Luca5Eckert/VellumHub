package com.vellumhub.auth.architecture;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.vellumhub.auth.architecture.fixtures.application.ForbiddenUseCase;
import com.vellumhub.auth.architecture.fixtures.infrastructure.ForbiddenAdapter;
import com.vellumhub.auth.architecture.fixtures.module.first.First;
import com.vellumhub.auth.architecture.fixtures.module.second.Second;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

class AuthArchitectureFitnessTest {
    private static final ArchRule MODULE_CYCLES = slices().matching("..module.(*)..")
            .should().beFreeOfCycles()
            .allowEmptyShould(false);

    @Test
    void modulesHaveNoDependencyCycles() {
        MODULE_CYCLES.check(new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.vellumhub.auth.module"));
    }

    @Test
    void cycleRuleRejectsMutualModuleDependencies() {
        var fixture = new ClassFileImporter().importClasses(First.class, Second.class);

        assertThat(MODULE_CYCLES.evaluate(fixture).getFailureReport().getDetails())
                .anySatisfy(violation -> assertThat(violation).contains("First", "Second"));
    }

    private static final ArchRule CORE_BOUNDARY = noClasses()
            .that().resideInAnyPackage("..application..", "..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..", "..presentation..")
            .allowEmptyShould(false);

    @Test
    void moduleCoreDoesNotDependOnAdapters() {
        CORE_BOUNDARY.check(new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.vellumhub.auth.module"));
    }

    @Test
    void boundaryRejectsUseCaseDependingOnAnAdapter() {
        var fixture = new ClassFileImporter().importClasses(ForbiddenUseCase.class, ForbiddenAdapter.class);

        assertThat(CORE_BOUNDARY.evaluate(fixture).getFailureReport().getDetails())
                .anySatisfy(violation -> assertThat(violation).contains("ForbiddenUseCase", "ForbiddenAdapter"));
    }
}
