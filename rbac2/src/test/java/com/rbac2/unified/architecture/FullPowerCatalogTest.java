package com.rbac2.unified.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;

/** FullPower 用例通过目录取得领域对象，禁止入口直接装配依赖或调用持久化端口。 */
@AnalyzeClasses(packages = "com.rbac2.unified.service.fullpower",
    importOptions = ImportOption.DoNotIncludeTests.class)
class FullPowerCatalogTest {
  private static final String APPLICATION = ".service.fullpower.application.";
  private static final String DOMAIN = ".service.fullpower.domain.";

  /** 目录直接使用端口，禁止通过另一个目录间接装配。 */
  @ArchTest
  static void applicationStructure(JavaClasses classes) {
    java.util.List<JavaClass> services = classes.stream()
        .filter(type -> type.getPackageName().contains(APPLICATION)).toList();
    assertThat(services).allMatch(type -> type.getSimpleName().endsWith("Service")
        && (isCatalog(type) || implementsUseCase(type)) && !type.isInterface() && !type.isRecord());
    assertThat(services.stream().map(type -> type.getPackageName().split("[.]application[.]")[1])
        .distinct().toList()).containsExactlyInAnyOrder("api", "app", "audit", "auth", "constraint",
            "department", "lifecycle", "permission", "request", "role", "user");
    assertThat(services.stream().filter(FullPowerCatalogTest::isCatalog)
        .flatMap(type -> type.getDirectDependenciesFromSelf().stream())
        .filter(dep -> isCatalog(dep.getTargetClass())).toList()).isEmpty();
    assertThat(services.stream().filter(FullPowerCatalogTest::implementsUseCase)
        .flatMap(type -> type.getMethods().stream())
        .filter(method -> method.getModifiers().contains(JavaModifier.PRIVATE)
            && !method.getName().startsWith("lambda$")).toList()).isEmpty();
  }

  /** 所有权限守卫和范围计算均留在领域层，入口不负责结果构造。 */
  @ArchTest
  static void catalogsOnlyLoadAndMap(JavaClasses classes) {
    assertThat(classes.stream().filter(FullPowerCatalogTest::isCatalog)
        .flatMap(type -> type.getMethodCallsFromSelf().stream())
        .filter(call -> call.getTargetOwner().getSimpleName().equals("LoginAttemptGuard")
            || java.util.Set.of("requireAdministrator", "requireTotalAdmin", "totalAdmin", "administrator",
                "departmentAdmin", "scope", "managedDepartmentIds", "validateAssignments",
                "validateRoleConfiguration").contains(call.getName())).toList()).isEmpty();
    assertThat(classes.stream().filter(FullPowerCatalogTest::implementsUseCase)
        .flatMap(type -> type.getConstructorCallsFromSelf().stream())
        .filter(call -> call.getTargetOwner().getPackageName().endsWith(".result")).toList()).isEmpty();
  }

  /** 用例入口只注入装配目录。 */
  @ArchTest
  static void useCasesOnlyInjectCatalogs(JavaClasses classes) {
    assertThat(classes.stream().filter(type -> type.getPackageName().contains(APPLICATION))
        .filter(FullPowerCatalogTest::implementsUseCase)
        .toList()).isNotEmpty().allSatisfy(type ->
            assertThat(type.getFields().stream().filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
                .map(field -> field.getRawType()).toList()).as(type.getName()).isNotEmpty().allSatisfy(dependency -> {
                  assertThat(dependency.getPackageName()).contains(APPLICATION);
                  assertThat(dependency.getSimpleName()).endsWith("CatalogService");
                  assertThat(dependency.getMethods()).anyMatch(method ->
                      method.getRawReturnType().getPackageName().contains(DOMAIN)
                          && !method.getRawReturnType().isInterface());
                }));
  }

  @ArchTest
  static void applicationDoesNotBuildModelsOrCallRepositories(JavaClasses classes) {
    assertThat(classes.stream().filter(type -> type.getPackageName().contains(APPLICATION))
        .filter(type -> !isCatalog(type))
        .flatMap(type -> type.getAccessesFromSelf().stream())
        .filter(call -> call.getTargetOwner().getPackageName().contains(DOMAIN))
        .filter(call -> call.getTargetOwner().isInterface()
            || ("<init>".equals(call.getName()) && !call.getTargetOwner().isRecord()))
        .toList()).isEmpty();
  }

  /** 每个用例都必须实际从目录取出领域对象。 */
  @ArchTest
  static void everyEntryUsesCatalog(JavaClasses classes) {
    assertThat(classes.stream().filter(FullPowerCatalogTest::implementsUseCase)
        .flatMap(type -> type.getMethods().stream())
        .filter(method -> method.getModifiers().contains(JavaModifier.PUBLIC))
        .filter(method -> method.getMethodCallsFromSelf().stream().noneMatch(call -> isCatalog(call.getTargetOwner())))
        .toList()).isEmpty();
  }

  /** 响应式查询的线程切换由基础设施完成。 */
  @ArchTest
  static void domainDoesNotSelectSchedulers(JavaClasses classes) {
    assertThat(classes.stream().filter(type -> type.getPackageName().contains(DOMAIN))
        .flatMap(type -> type.getDirectDependenciesFromSelf().stream())
        .filter(dependency -> dependency.getTargetClass().getPackageName().equals("reactor.core.scheduler"))
        .toList()).isEmpty();
  }

  private static boolean implementsUseCase(JavaClass type) {
    return type.getRawInterfaces().stream().anyMatch(it -> it.getSimpleName().endsWith("UseCase"));
  }

  private static boolean isCatalog(JavaClass type) {
    return type.getPackageName().contains(APPLICATION) && type.getSimpleName().endsWith("CatalogService")
        && !implementsUseCase(type);
  }
}
