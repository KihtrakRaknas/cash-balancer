package com.kihtrak.cashbalancer;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ArchitectureTests {

	private static final String HTTP_ADAPTERS = "..adapter.in.http..";
	private static final String[] FIREBASE_SDK = {
			"com.google.firebase..", "com.google.cloud.firestore..", "com.google.firestore.."
	};

	private static final JavaClasses PRODUCTION = new ClassFileImporter()
			.withImportOption(new ImportOption.DoNotIncludeTests())
			.importPackagesOf(CashBalancerApplication.class);

	// Feature packages can be absent until their first implementation lands.
	@Test
	void domainIsIndependentOfFrameworks() {
		noClasses().that().resideInAPackage("..domain..")
				.should().dependOnClassesThat().resideInAnyPackage(
						"org.springframework..", "com.fasterxml.jackson..", "tools.jackson..")
				.allowEmptyShould(true)
				.check(PRODUCTION);
	}

	@Test
	void applicationDoesNotDependOnAdaptersOrInfrastructure() {
		noClasses().that().resideInAPackage("..application..")
				.should().dependOnClassesThat().resideInAnyPackage("..adapter..", "..infrastructure..")
				.allowEmptyShould(true)
				.check(PRODUCTION);
	}

	@Test
	void httpAdaptersDoNotAccessRepositoriesDirectly() {
		noClasses().that().resideInAPackage(HTTP_ADAPTERS)
				.should().dependOnClassesThat().resideInAnyPackage(
						"..application.port.out..", "..adapter.out..", "..infrastructure.memory..",
						"..infrastructure.firebase.firestore..")
				.allowEmptyShould(true)
				.check(PRODUCTION);
	}

	@Test
	void generatedTypesStayWithinHttpAdapters() {
		noClasses().that().resideOutsideOfPackages(HTTP_ADAPTERS, "..generated..")
				.should().dependOnClassesThat().resideInAPackage("..generated..")
				.check(PRODUCTION);
	}

	@Test
	void firebaseSdkStaysWithinFirebaseInfrastructure() {
		noClasses().that().resideOutsideOfPackage("..infrastructure.firebase..")
				.should().dependOnClassesThat().resideInAnyPackage(FIREBASE_SDK)
				.check(PRODUCTION);
	}
}
