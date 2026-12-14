package com.rbac2.unified.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 两种实现独立建模，业务对象对齐，持久化协调者不同。 */
@AnalyzeClasses(packages = "com.rbac2.unified", importOptions = ImportOption.DoNotIncludeTests.class)
class DomainAlignmentTest {
  private static final String ROOT = "com.rbac2.unified.service.";

  /** 校验 DDD 模型、仓储和应用服务的职责及数量。 */
  @ArchTest
  static void dddPackageStructure(JavaClasses classes) {
    String root = ROOT + "ddd.";
    List<JavaClass> types = classes.stream().filter(type -> type.getPackageName().startsWith(root))
        .toList();
    List<JavaClass> models = types.stream()
        .filter(type -> type.getPackageName().equals(root + "domain.model")).toList();
    List<JavaClass> ports = types.stream()
        .filter(type -> type.getPackageName().equals(root + "domain.repository")).toList();
    List<JavaClass> services = types.stream()
        .filter(type -> type.getPackageName().startsWith(root + "application.")).toList();

    assertThat(models.stream().filter(type -> !type.getName().contains("$")).toList()).hasSize(35);
    assertThat(models).noneMatch(JavaClass::isInterface)
        .noneMatch(type -> type.isAssignableTo(Throwable.class));
    assertThat(models).extracting(JavaClass::getSimpleName)
        .doesNotContain("Operator", "ManagementScope", "OperationTarget");
    assertThat(ports).hasSize(16).allMatch(JavaClass::isInterface);
    assertThat(services).hasSize(19).noneMatch(JavaClass::isInterface)
        .noneMatch(type -> type.isEnum() || type.isRecord() || type.isAssignableTo(Throwable.class))
        .allMatch(type -> type.getSimpleName().endsWith("Service")
            || type.getSimpleName().endsWith("ResultMapper"));
    assertThat(services).filteredOn(type -> type.getSimpleName().endsWith("ResultMapper"))
        .extracting(JavaClass::getSimpleName)
        .containsExactlyInAnyOrder("RoleResultMapper", "ConstraintResultMapper");
    services.stream().filter(type -> type.getSimpleName().endsWith("ResultMapper")).forEach(mapper ->
        assertThat(mapper.getDirectDependenciesFromSelf()).as(mapper.getName())
            .noneMatch(dependency -> {
              JavaClass target = dependency.getTargetClass();
              return target.getPackageName().startsWith(root + "domain.repository")
                  || target.getSimpleName().matches("Ddd.*Service");
            }));
    assertThat(services.stream().map(type -> type.getPackageName().substring((root + "application.").length()))
        .distinct().toList()).containsExactlyInAnyOrder("api", "app", "audit", "auth", "constraint", "department",
            "lifecycle", "permission", "request", "role", "user");
    assertThat(types).hasSize(models.size() + ports.size() + services.size());
  }

  /** 核心实体和值对象必须参与业务调用，不能仅声明同名空类。 */
  @ArchTest
  static void bothImplementationsUseTheSameModels(JavaClasses classes) {
    String prefix = ROOT + "ddd.domain.model.";
    List<String> models = classes.stream().filter(type -> type.getName().startsWith(prefix))
        .filter(type -> !type.getName().contains("$") && !type.isInterface())
        .map(JavaClass::getSimpleName)
        .filter(name -> !name.equals("DomainPage"))
        .distinct()
        .toList();
    assertThat(models).contains("User", "Role", "RoleCreationRequest", "BusinessApplication",
        "PermissionRequest", "OperationJournal", "ResourceRemoval", "ApplicationAdmission");
    for (String design : List.of("ddd", "fullpower")) {
      String domain = ROOT + design + ".domain.";
      assertThat(classes.stream().filter(type -> type.getName().startsWith(domain))
          .filter(type -> !type.isInterface() && !type.getMethods().isEmpty())
          .filter(type -> type.getAccessesToSelf().stream().anyMatch(access ->
              !access.getOriginOwner().equals(type) && access.getOriginOwner().getName().startsWith(ROOT + design)))
          .map(JavaClass::getSimpleName)
          .distinct()
          .toList())
          .as(design).containsAll(models);
    }
  }

  /** DDD 只接收应用服务已加载的领域数据。 */
  @ArchTest
  static void dddDoesNotLoadOrPersistFromModels(JavaClasses classes) {
    assertThat(classes.stream().filter(type -> type.getPackageName().equals(ROOT + "ddd.domain.model"))
        .flatMap(type -> type.getDirectDependenciesFromSelf().stream())
        .filter(dep -> dep.getTargetClass().getPackageName().equals(ROOT + "ddd.domain.repository")
            || dep.getTargetClass().getSimpleName().matches(".*(Repository|Gateway|CatalogService)")
            || dep.getTargetClass().getPackageName().startsWith(ROOT + "port."))
        .toList()).isEmpty();
  }

  /** 登录与用户维护操作同一个用户聚合。 */
  @ArchTest
  static void loginBelongsToTheFullPowerUser(JavaClasses classes) {
    JavaClass entry = classes.get(ROOT + "fullpower.application.auth.FullPowerSessionService");
    assertThat(entry.getMethodCallsFromSelf()).anyMatch(call -> call.getName().equals("login")
        && call.getTargetOwner().getName().equals(ROOT + "fullpower.domain.model.User"));
  }

  /** 通过目录创建的协作者不能再由领域或适配器自行拼装。 */
  @ArchTest
  static void catalogsConstructFullPowerModels(JavaClasses classes) {
    String domain = ROOT + "fullpower.domain.";
    assertThat(classes.stream().flatMap(type -> type.getConstructorCallsFromSelf().stream())
        .filter(call -> call.getTargetOwner().getName().startsWith(domain))
        .filter(call -> !call.getTargetOwner().getName().contains("$") && !call.getTargetOwner().isRecord()
            && !call.getTargetOwner().isEnum())
        .filter(call -> !call.getOriginOwner().equals(call.getTargetOwner()))
        .filter(call -> !call.getOriginOwner().getSimpleName().endsWith("CatalogService"))
        .toList()).isEmpty();
  }

  /** 两种设计的角色变更都由用户计算，只有满血模型主动写回。 */
  @ArchTest
  static void userOwnsBusinessRoleChanges(JavaClasses classes) {
    JavaClass dddUser = classes.get(ROOT + "ddd.domain.model.User");
    JavaClass fullPowerUser = classes.get(ROOT + "fullpower.domain.model.User");
    for (JavaClass user : List.of(dddUser, fullPowerUser)) {
      assertThat(user.getMethods().stream().map(method -> method.getName()).toList())
          .as(user.getName()).contains("replaceBusinessRoles", "grantBusinessRoles", "revokeBusinessRoles");
    }
    assertThat(fullPowerUser.getMethodCallsFromSelf()).anyMatch(call ->
        call.getTargetOwner().getSimpleName().equals("UserRoleRepository") && call.getName().equals("replace"));
  }

  /** 两种实现的实体状态一致，满血模型仅增加一个可重新装配的依赖包。 */
  @ArchTest
  static void entityStateMatches(JavaClasses classes) {
    for (String name : List.of("Api", "AuthorizationRule", "BusinessApplication", "Department",
        "PermissionDefinition", "PermissionRequest", "Role", "RoleCreationRequest", "User")) {
      JavaClass entity = classes.get(ROOT + "fullpower.domain.model." + name);
      assertThat(entity.getModifiers()).contains(JavaModifier.PUBLIC, JavaModifier.FINAL);
      assertThat(entity.isRecord() || entity.isEnum() || entity.isInterface()).isFalse();
      Map<String, String> expected = nonStaticFields(classes.get(ROOT + "ddd.domain.model." + name));
      String group = List.of("BusinessApplication", "PermissionDefinition").contains(name) ? "Application" : name;
      expected.put("dependencies", ROOT + "fullpower.domain.collaboration." + group + "Dependencies");
      assertThat(nonStaticFields(entity)).as(name).containsExactlyInAnyOrderEntriesOf(expected);
      assertThat(entity.getField("dependencies").getModifiers()).contains(JavaModifier.PRIVATE, JavaModifier.TRANSIENT);
      assertThat(entity.getMethods()).extracting(method -> method.getName()).contains("create", "restore", "attach");
    }
  }

  /** 领域四个包各司其职，模型内也不能嵌套接口。 */
  @ArchTest
  static void fullPowerPackages(JavaClasses classes) {
    String root = ROOT + "fullpower.domain.";
    List<JavaClass> domain = classes.stream().filter(type -> type.getName().startsWith(root)).toList();
    assertThat(domain.stream().map(JavaClass::getPackageName).distinct().toList())
        .containsExactlyInAnyOrder(root + "model", root + "repository", root + "gateway", root + "collaboration");
    assertThat(domain.stream().filter(type -> type.getPackageName().equals(root + "model")).toList())
        .noneMatch(JavaClass::isInterface);
    List<JavaClass> top = domain.stream().filter(type -> !type.getName().contains("$")).toList();
    assertThat(domain.stream().filter(type -> type.getPackageName().equals(root + "gateway")
        || type.getPackageName().equals(root + "repository")).toList()).allMatch(JavaClass::isInterface);
    for (String port : List.of("repository", "gateway")) {
      assertThat(top.stream().filter(type -> type.getPackageName().equals(root + port)).toList())
          .hasSize(11).allMatch(JavaClass::isInterface);
    }
    assertThat(domain.stream().filter(type -> type.getPackageName().equals(root + "collaboration")).toList())
        .hasSize(11).allMatch(type -> type.isRecord() && type.getSimpleName().endsWith("Dependencies"));
    List<String> expected = new java.util.ArrayList<>(List.of("AccountAccess", "AccountAuthorization",
        "ApplicationPrivileges", "IdentityDirectory", "PermissionSettlement", "ReactiveAccountAccess",
        "SessionAccess"));
    classes.stream().filter(type -> type.getPackageName().equals(ROOT + "ddd.domain.model"))
        .filter(type -> !type.getName().contains("$")).map(JavaClass::getSimpleName).forEach(expected::add);
    assertThat(top.stream().filter(type -> type.getPackageName().equals(root + "model"))
        .map(JavaClass::getSimpleName).toList()).containsExactlyInAnyOrderElementsOf(expected);
  }

  /**
   * 标杆模块（User + 登录）：FullPower 用例服务只做事务边界与转发，不保留结果映射或业务辅助方法。
   */
  @ArchTest
  static void fullPowerUserServicesStayThin(JavaClasses classes) {
    for (String serviceName : List.of(
        "fullpower.application.user.FullPowerUserService",
        "fullpower.application.user.FullPowerUserAuthorizationService",
        "fullpower.application.auth.FullPowerSessionService")) {
      JavaClass service = classes.get(ROOT + serviceName);
      assertThat(service.getMethods().stream()
          .filter(method -> method.getModifiers().contains(JavaModifier.PRIVATE))
          .toList()).as(serviceName + " 不应保留私有映射或业务辅助方法").isEmpty();
    }
  }

  /**
   * 标杆模块（User + 登录）：CatalogService 只做加载、装配与结果映射，不执行限流、权限、范围等任何业务判断。
   */
  @ArchTest
  static void userAndLoginCatalogsContainNoBusinessChecks(JavaClasses classes) {
    for (String catalogName : List.of(
        "fullpower.application.auth.SessionCatalogService",
        "fullpower.application.user.UserCatalogService")) {
      JavaClass catalog = classes.get(ROOT + catalogName);
      assertThat(catalog.getDirectDependenciesFromSelf().stream()
          .map(dep -> dep.getTargetClass().getSimpleName())
          .filter(name -> List.of("SessionUser", "AuthenticationFailure").contains(name))
          .toList()).as(catalogName + " 不应依赖操作者或认证失败异常").isEmpty();
      assertThat(catalog.getMethodCallsFromSelf().stream()
          .filter(call -> call.getTargetOwner().getSimpleName().equals("LoginAttemptGuard")
              || (call.getTargetOwner().getSimpleName().equals("DepartmentTree")
                  && List.of("scope", "managedDepartmentIds").contains(call.getName())))
          .toList()).as(catalogName + " 不应调用限流或管理范围业务判断").isEmpty();
      assertThat(catalog.getFields().stream()
          .filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
          .map(field -> field.getRawType().getSimpleName())
          .filter(name -> name.endsWith("CatalogService"))
          .toList()).as(catalogName + " 不应嵌套注入其他 CatalogService").isEmpty();
    }
  }

  private static Map<String, String> nonStaticFields(JavaClass type) {
    return type.getFields().stream()
        .filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
        .collect(Collectors.toMap(JavaField::getName, field -> field.reflect().getGenericType().getTypeName()
            .replace(ROOT + "ddd.domain.model.", ROOT + "fullpower.domain.model.")));
  }
}
