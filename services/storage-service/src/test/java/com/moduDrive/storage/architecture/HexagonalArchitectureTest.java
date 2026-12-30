package com.moduDrive.storage.architecture;

import com.moduDrive.common.core.validation.SelfValidating;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

import java.util.UUID;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.INTERFACES;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameEndingWith;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

class HexagonalArchitectureTest {

    private final JavaClasses classes = new ClassFileImporter()
            .importPackages("com.moduDrive.storage");

    @Test
    void domainDoesNotDependOnApplicationOrAdapter() {
        ArchRule rule = noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("..application..", "..adapter..")
                .allowEmptyShould(true);
        rule.check(classes);
    }

    @Test
    void applicationDoesNotDependOnAdapter() {
        ArchRule rule = noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAPackage("..adapter..")
                .allowEmptyShould(true);
        rule.check(classes);
    }

    @Test
    void applicationDoesNotDependOnConfigOrCrossServiceDtos() {
        ArchRule rule = noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "com.moduDrive.storage.config..", "com.moduDrive.common.api..");
        rule.check(classes);
    }

    @Test
    void domainDoesNotDependOnFrameworks() {
        ArchRule rule = noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..", "jakarta..", "org.hibernate..",
                        "tools.jackson..", "com.fasterxml.jackson..", "org.slf4j..");
        rule.check(classes);
    }

    @Test
    void jpaEntitiesStayInPersistenceAdapter() {
        ArchRule rule = classes().that().areAnnotatedWith("jakarta.persistence.Entity")
                .should().resideInAPackage("..adapter.out.persistence..")
                .andShould().onlyHaveDependentClassesThat().resideInAPackage("..adapter.out.persistence..")
                .allowEmptyShould(true);
        rule.check(classes);
    }

    @Test
    void commandsValidateThemselves() {
        ArchRule rule = classes().that().resideInAPackage("..application.port.in.command..")
                .and().areTopLevelClasses()
                .should().beAssignableTo(SelfValidating.class);
        rule.check(classes);
    }

    @Test
    void servicesDoNotInjectUseCases() {
        ArchRule rule = noFields().that().areDeclaredInClassesThat().resideInAPackage("..application.service..")
                .should().haveRawType(simpleNameEndingWith("UseCase"));
        rule.check(classes);
    }

    @Test
    void inSideDoesNotDependOnOutPorts() {
        ArchRule rule = noClasses().that().resideInAnyPackage("..adapter.in..", "..application.port.in..")
                .should().dependOnClassesThat().resideInAPackage("..application.port.out..");
        rule.check(classes);
    }

    @Test
    void applicationUsesOnlyAllowedSpringPackages() {
        ArchRule rule = noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat(resideInAPackage("org.springframework..")
                        .and(resideOutsideOfPackages(
                                "org.springframework.stereotype..", "org.springframework.transaction..",
                                "org.springframework.beans.factory.annotation..", "org.springframework.dao..",
                                "org.springframework.web.util..")));
        rule.check(classes);
    }

    @Test
    void outPortsDoNotTakeTwoRawIds() {
        // 타입이 같은 id가 둘이면 순서를 바꿔 넘겨도 컴파일된다
        ArchRule rule = noMethods().that().areDeclaredInClassesThat().resideInAPackage("..application.port.out..")
                .should().haveRawParameterTypes(describe("two or more UUIDs",
                        types -> types.stream().filter(type -> type.isEquivalentTo(UUID.class)).count() > 1))
                .allowEmptyShould(true);
        rule.check(classes);
    }

    @Test
    void loggersComeFromSlf4jAnnotation() {
        // Lombok은 클래스에 log 필드를 만들므로 직접 선언한 logger와 인터페이스의 logger를 잡는다
        ArchRule rule = fields().that().haveRawType(Logger.class)
                .should().haveName("log")
                .andShould().beDeclaredInClassesThat(not(INTERFACES))
                .allowEmptyShould(true);
        rule.check(classes);
    }
}
