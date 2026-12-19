package tech.harishr.nexusbank.common.web;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BoundaryTests {

	@Test
	void sharedContractDoesNotRequireServletOrReactiveRuntime() {
		var rule = noClasses().that().haveSimpleNameNotContaining("Mvc")
				.should().dependOnClassesThat().resideInAnyPackage("jakarta.servlet..", "reactor..", "org.springframework.web.servlet..");
		var importer = new ClassFileImporter();
		rule.check(importer.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
				.importPackagesOf(RequestDiagnostics.class));
		assertThatThrownBy(() -> rule.check(importer.importClasses(ForbiddenDependency.class)))
				.isInstanceOf(AssertionError.class).hasMessageContaining("jakarta.servlet");
	}

	static class ForbiddenDependency {
		jakarta.servlet.ServletRequest request;
	}
}
