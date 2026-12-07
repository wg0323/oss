package com.osplatform.platform;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 包结构与依赖边界断言，对应详细设计 §1.2。
 *
 * @author os-platform
 */
@AnalyzeClasses(packages = "com.osplatform.platform", importOptions = ImportOption.DoNotIncludeTests.class)
class PackageBoundaryTest {

    @ArchTest
    static final ArchRule service_package_should_contain_only_interfaces =
            classes().that().resideInAPackage("..service").should().beInterfaces();

    @ArchTest
    static final ArchRule controller_should_not_depend_on_mapper =
            noClasses().that().resideInAPackage("..controller..")
                    .should().dependOnClassesThat().resideInAPackage("..mapper..")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule controller_should_not_depend_on_service_impl =
            noClasses().that().resideInAPackage("..controller..")
                    .should().dependOnClassesThat().resideInAPackage("..service.impl..")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule common_should_not_depend_on_business_modules =
            noClasses().that().resideInAPackage("..common..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "..app..", "..auth..", "..file..", "..upload..",
                            "..quota..", "..audit..", "..reconcile..", "..openapi..", "..infra..");

    @ArchTest
    static final ArchRule infra_should_not_depend_on_business_modules =
            noClasses().that().resideInAPackage("..infra..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "..app..", "..auth..", "..file..", "..upload..",
                            "..quota..", "..audit..", "..reconcile..", "..openapi..")
                    .allowEmptyShould(true);
}
