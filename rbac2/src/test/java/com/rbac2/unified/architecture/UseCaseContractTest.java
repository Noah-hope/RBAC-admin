package com.rbac2.unified.architecture;

import com.rbac2.unified.service.port.auth.gateway.PasswordHasher;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import static org.assertj.core.api.Assertions.assertThat;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

/** 所有共享用例只声明业务契约。 */
@AnalyzeClasses(packages = "com.rbac2.unified.service.port", importOptions = ImportOption.DoNotIncludeTests.class)
class UseCaseContractTest {
  /** 所有用例操作都由各业务实现显式提供。 */
  @ArchTest
  static final ArchRule USE_CASES_ONLY_DECLARE_OPERATIONS =
      methods().that().areDeclaredInClassesThat().haveSimpleNameEndingWith("UseCase")
          .should().haveModifier(JavaModifier.ABSTRACT);

  /** 用例接口中的操作结果由 result 包声明。 */
  @ArchTest
  static void useCasesDoNotDeclareNestedTypes(JavaClasses classes) {
    assertThat(classes.stream().filter(type -> type.getEnclosingClass()
        .filter(owner -> owner.getSimpleName().endsWith("UseCase")).isPresent()).toList())
        .as("共享用例接口内声明的类型")
        .isEmpty();
  }

  /** 密码摘要适配器负责判断摘要升级条件。 */
  @ArchTest
  static final ArchRule PASSWORD_UPGRADE_IS_EXPLICIT =
      methods().that().areDeclaredIn(PasswordHasher.class)
          .should().haveModifier(JavaModifier.ABSTRACT);
}
