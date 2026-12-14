package com.rbac2.unified.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.port.auth.ReactivePermissionCheckUseCase;
import com.rbac2.unified.service.shared.SessionUser;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 验证共用层不依赖具体实现，领域对象只通过端口协作。 */
@AnalyzeClasses(
    packages = "com.rbac2.unified",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ServiceDependencyTest {

  /** 结构化实现的顶层类型统一使用 Structured 前缀和 Service 后缀。 */
  @ArchTest
  static void structuredTopLevelTypesAreServices(JavaClasses classes) {
    assertThat(classes.stream()
        .filter(JavaClass.Predicates.resideInAPackage("..service.structured.."))
        .filter(type -> !type.isNestedClass())
        .map(JavaClass::getSimpleName)
        .toList()).isNotEmpty().allSatisfy(name -> assertThat(name).startsWith("Structured").endsWith("Service"));
  }

  /** DDD 共享用例由应用服务直接实现。 */
  @ArchTest
  static void dddUseCasesBelongToApplicationServices(JavaClasses classes) {
    List<JavaClass> implementations = classes.stream()
        .filter(type -> type.getPackageName().contains(".service.ddd."))
        .filter(type -> type.getRawInterfaces().stream().anyMatch(contract ->
            contract.getPackageName().contains(".service.port.") && contract.getSimpleName().endsWith("UseCase")))
        .toList();
    assertThat(implementations).isNotEmpty().allSatisfy(type -> {
      assertThat(type.getPackageName()).as(type.getSimpleName()).contains(".service.ddd.application.");
      assertThat(type.getSimpleName()).startsWith("Ddd").endsWith("Service");
    });
  }

  /** 管理身份由共享操作人判断，业务模块不向部门服务借用静态权限守卫。 */
  @ArchTest
  static void managementGuardsBelongToActor(JavaClasses classes) {
    Set<String> guards = Set.of("requireAdministrator", "requireTotalAdministrator", "requireTotalAdmin",
        "requireTotal", "isTotalAdmin", "total");
    assertThat(classes.stream()
        .filter(type -> type.getPackageName().contains(".service.structured.")
            || type.getPackageName().contains(".service.ddd.")
            || type.getPackageName().contains(".service.fullpower."))
        .flatMap(type -> type.getMethods().stream())
        .filter(method -> guards.contains(method.getName()))
        .filter(method -> method.getRawParameterTypes().size() == 1
            && method.getRawParameterTypes().getFirst().isEquivalentTo(SessionUser.class))
        .toList()).as("重复的管理身份守卫").isEmpty();
  }

  /** 每个 DDD 用例独立编排，禁止注入或调用其他应用服务。 */
  @ArchTest
  static void dddServicesDoNotDependOnEachOther(JavaClasses classes) {
    List<JavaClass> services = classes.stream()
        .filter(JavaClass.Predicates.resideInAPackage("..service.ddd.application.."))
        .filter(type -> type.getSimpleName().endsWith("Service"))
        .toList();
    for (JavaClass service : services) {
      assertThat(service.getDirectDependenciesFromSelf())
          .as(service.getName())
          .filteredOn(dependency -> services.contains(dependency.getTargetClass()))
          .isEmpty();
    }
    assertThat(services).hasSize(17);
  }

  /** DDD 响应式入口不引用同步应用服务的内部类型。 */
  @ArchTest
  static final ArchRule DDD_REACTIVE_AUTH_IS_INDEPENDENT =
      noClasses().that().haveSimpleName("DddReactivePermissionCheckService")
          .should().dependOnClassesThat().haveNameMatching(".*[.]DddPermissionCheckService.*");


  /** 响应式鉴权不依赖同步服务及其内部类型。 */
  @ArchTest
  static final ArchRule REACTIVE_AUTH_IS_INDEPENDENT =
      noClasses().that().haveSimpleName("FullPowerReactivePermissionCheckService")
          .should().dependOnClassesThat().haveNameMatching(".*[.]FullPowerPermissionCheckService.*");

  /** 目录、应用服务与专属适配器都只在 FullPower Profile 注册。 */
  @ArchTest
  static void fullPowerComponentsRequireProfile(JavaClasses classes) {
    classes.stream()
        .filter(type -> type.getPackageName().contains(".service.fullpower.application.")
            || type.getPackageName().contains(".infrastructure.fullpower."))
        .filter(type -> type.isAnnotatedWith(Component.class)
            || type.isAnnotatedWith(Service.class)
            || type.isAnnotatedWith(Repository.class))
        .forEach(type -> {
          Profile profile = type.reflect().getAnnotation(Profile.class);
          assertThat(profile).as(type.getName()).isNotNull();
          assertThat(profile.value()).as(type.getName()).containsExactly("fullpower");
        });
  }

  /** HTTP 请求处理属于 API，R2DBC 适配器只提供数据。 */
  @ArchTest
  static final ArchRule WEBFLUX_REQUESTS_STAY_IN_API =
      noClasses().that().resideInAPackage("..infrastructure..")
          .should().dependOnClassesThat().haveFullyQualifiedName(
              "org.springframework.web.reactive.function.server.ServerRequest");

  /** 响应式鉴权仍是应用用例，由业务层实现。 */
  @ArchTest
  static final ArchRule REACTIVE_USE_CASES_STAY_IN_SERVICE =
      noClasses().that().resideInAPackage("..infrastructure..")
          .should().beAssignableTo(ReactivePermissionCheckUseCase.class);

  /** 业务实现通过中立契约传递输入和结果，避免被 HTTP 对象绑定。 */
  @ArchTest
  static final ArchRule SERVICES_DO_NOT_USE_HTTP_MODELS =
      noClasses().that().resideInAPackage("..service..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "com.rbac2.unified.api..", "org.springframework.web..", "jakarta.servlet..");

  /** 共享 API 通过用例和端口调用业务，不选择实现或读取持久化数据。 */
  @ArchTest
  static final ArchRule API_DOES_NOT_SELECT_IMPLEMENTATIONS =
      noClasses().that().resideInAPackage("com.rbac2.unified.api..")
          .should().dependOnClassesThat().resideInAnyPackage("..service.ddd..", "..service.structured..",
              "..service.fullpower..",
              "com.rbac2.unified.infrastructure..");

  /** 用例及网关两类端口可以由新的实现复用，与框架和实现无关。 */
  @ArchTest
  static final ArchRule PORTS_ARE_IMPLEMENTATION_INDEPENDENT =
      noClasses().that().resideInAPackage("..service.port..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "..service.ddd..", "..service.structured..", "..service.fullpower..", "com.rbac2.unified.infrastructure..",
              "org.springframework..", "jakarta.persistence..", "com.fasterxml.jackson..");

  /** Web 与持久化层不能直接依赖任一套 Service 实现。 */
  @ArchTest
  static final ArchRule SHARED_LAYERS_ARE_PROFILE_INDEPENDENT =
      noClasses()
          .that().resideInAnyPackage("..controller..", "..mapper..", "..entity..", "..dto..", "..vo..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "..service.ddd..", "..service.structured..", "..service.fullpower..");

  /** 领域规则只依赖自身领域类型和语言基础类型，不依赖聚合组装或持久化技术。 */
  @ArchTest
  static final ArchRule DOMAIN_IS_PURE =
      noClasses()
          .that().resideInAnyPackage("..service.ddd.domain..", "..service.fullpower.domain..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "org.springframework..", "jakarta.persistence..", "cn.edu.xmu.clonefactory..",
              "com.rbac2.unified.api..", "com.rbac2.unified.infrastructure..",
              "..service.ddd.application..", "..service.fullpower.application..",
              "..service.structured..");

  /** 领域层只复用共享协作网关，业务用例和传输契约由应用层提供。 */
  @ArchTest
  static final ArchRule DOMAIN_USES_ONLY_GATEWAY_CONTRACTS =
      noClasses().that().resideInAnyPackage("..service.ddd.domain..", "..service.fullpower.domain..")
          .should().dependOnClassesThat(com.tngtech.archunit.base.DescribedPredicate.describe("共享业务契约",
              type -> type.getPackageName().contains(".service.port.")
                  && !type.getPackageName().endsWith(".gateway")));

  /** 应用服务通过领域仓储和应用端口使用数据。 */
  @ArchTest
  static final ArchRule APPLICATION_DOES_NOT_TOUCH_PERSISTENCE =
      noClasses()
          .that().resideInAnyPackage("..service.ddd.application..", "..service.fullpower.application..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "com.rbac2.unified.infrastructure..",
              "..service.structured..", "jakarta.persistence..", "org.springframework.data..");

  /** FullPower 组合共享端口和设施，拥有独立于 DDD 的领域模型。 */
  @ArchTest
  static final ArchRule FULLPOWER_IS_INDEPENDENT =
      noClasses().that().resideInAnyPackage("..service.fullpower..", "..infrastructure.fullpower..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "..service.ddd..", "..service.structured..", "..infrastructure.ddd..");

  /** FullPower 的应用入口不得注入其他用例实现作为后备。 */
  @ArchTest
  static final ArchRule FULLPOWER_DOES_NOT_DELEGATE_TO_USE_CASES =
      noFields().that().areDeclaredInClassesThat().resideInAPackage("..fullpower.application..")
          .should().haveRawType(com.tngtech.archunit.base.DescribedPredicate.describe(
              "共享 UseCase", type -> type.getPackageName().contains(".service.port.")
                  && type.getSimpleName().endsWith("UseCase")));

  /** 结构化服务直接操作共享持久化组件，技术能力通过端口获得。 */
  @ArchTest
  static final ArchRule STRUCTURED_USES_SHARED_TECHNICAL_PORTS =
      noClasses().that().resideInAPackage("..service.structured..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "..infrastructure.security..", "..infrastructure.config..", "..infrastructure.audit..",
              "..infrastructure.cache..", "..infrastructure.ddd..", "..infrastructure.fullpower..",
              "..service.ddd..", "..service.fullpower..");

  /** DDD 领域模型和应用服务均不得依赖持久化实现或另外两套业务实现。 */
  @ArchTest
  static final ArchRule DDD_IS_INDEPENDENT =
      noClasses().that().resideInAPackage("..service.ddd..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "..service.structured..", "..service.fullpower..", "com.rbac2.unified.infrastructure..");

  /** 快照加密、保存及事件投递统一交给共享审计设施。 */
  @ArchTest
  static final ArchRule AUDIT_WRITES_ARE_SHARED =
      noClasses().that().resideInAnyPackage("..service..", "..infrastructure.ddd..", "..infrastructure.fullpower..")
          .should().dependOnClassesThat().haveNameMatching(".*[.](OperationLog(Target)?Mapper|AuditCommitted)");

  /** 装配目录不处理用例命令。 */
  @ArchTest
  static final ArchRule CATALOGS_DO_NOT_EXECUTE_COMMANDS =
      noClasses().that().resideInAPackage("..fullpower.application..")
          .and().haveSimpleNameEndingWith("CatalogService")
          .should().dependOnClassesThat().resideInAPackage("..port.*.command..");

  /** 写操作的先后关系由领域对象保障，应用层不能绕开领域校验直接提交。 */
  @ArchTest
  static void fullPowerWritesStayInDomain(JavaClasses classes) {
    // 只允许已审查的读取和事务锁。新增端口调用必须先确认其职责。
    Set<String> allowed = Set.of(
        "ApiRepository.find", "ApiRepository.list",
        "ApplicationRepository.find", "ApplicationRepository.list", "ApplicationRepository.permissions",
        "AuthorizationChanges.lockChanges", "AuthorizationRuleRepository.lockChanges",
        "AuthorizationRuleRepository.findById",
        "DepartmentRepository.find", "ManagedUserRepository.assignments", "ManagedUserRepository.find",
        "ManagedUserRepository.lock", "PermissionCatalogReader.read", "PermissionRequestRepository.find",
        "RoleRepository.search", "RoleRepository.snapshot", "RoleRequestRepository.find",
        "RoleRequestRepository.applicantNames", "UserRoleRepository.lockUsers",
        "OperationLogReader.searchAll", "OperationLogReader.searchInDepartments");
    List<JavaMethodCall> bypasses = classes.stream()
        .filter(type -> type.getPackageName().contains(".service.fullpower.application."))
        .flatMap(type -> type.getMethodCallsFromSelf().stream())
        .filter(call -> call.getTargetOwner().getPackageName().contains(".service.fullpower.domain.")
            || call.getTargetOwner().getPackageName().endsWith(".gateway"))
        .filter(call -> call.getTargetOwner().isInterface())
        .filter(call -> !allowed.contains(call.getTargetOwner().getSimpleName() + "." + call.getName())).toList();
    assertThat(bypasses).as("应用层存在未经审查的领域端口调用").isEmpty();
  }

  /** 用例与领域仓储、网关仅描述契约。 */
  @ArchTest
  static final ArchRule CONTRACTS_ARE_INTERFACES =
      classes().that().resideInAnyPackage("..service.port..", "..service.*.domain..")
          .and().haveNameMatching(".*(UseCase|Repository|Gateway)")
          .should().beInterfaces();

  /** 命令、查询和结果不暴露可写字段，兼容 CloneFactory 的私有字段绑定。 */
  @ArchTest
  static final ArchRule CONTRACT_FIELDS_ARE_ENCAPSULATED =
      fields().that().areDeclaredInClassesThat().resideInAnyPackage(
          "..service.port.*.command..", "..service.port.*.query..", "..service.port.*.result..")
          .and().areNotStatic().should().bePrivate();

  /** 共享基础类型不引用上层业务接口、查询结果或具体业务实现。 */
  @ArchTest
  static final ArchRule SHARED_TYPES_ARE_INDEPENDENT =
      noClasses().that().resideInAPackage("..service.shared..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "..service.port..", "..service.structured..", "..service.ddd..", "..service.fullpower..",
              "com.rbac2.unified.infrastructure..");

  /** 约束、权限、角色与申请的共享契约必须能单向引用。 */
  @ArchTest
  static final ArchRule USE_CASE_MODULES_ARE_ACYCLIC =
      slices().matching("com.rbac2.unified.service.port.(*)..").should().beFreeOfCycles();

  /** 跨聚合的准入判断不应造成应用和权限领域互相依赖。 */
  @ArchTest
  static final ArchRule DDD_DOMAIN_MODULES_ARE_ACYCLIC =
      slices().matching("com.rbac2.unified.service.ddd.domain.(*)..").should().beFreeOfCycles();

  /** FullPower 领域层按 model / repository / gateway / collaboration 分层，gateway 端口不反向依赖其他领域分层。 */
  @ArchTest
  static final ArchRule FULLPOWER_GATEWAYS_ARE_INDEPENDENT =
      noClasses().that().resideInAPackage("..service.fullpower.domain.gateway..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "..service.fullpower.domain.collaboration..",
              "..service.fullpower.domain.repository..");

  /** 三套同步实现都应提供各项共享业务操作，响应式入口按需求独立装配。 */
  @ArchTest
  static void allSynchronousUseCasesHaveThreeImplementations(JavaClasses classes) {
    classes.stream().filter(type -> type.getPackageName().contains(".service.port."))
        .filter(type -> type.getSimpleName().endsWith("UseCase"))
        .filter(type -> !type.isEquivalentTo(ReactivePermissionCheckUseCase.class))
        .forEach(contract -> assertThat(contract.getAllSubclasses().stream()
            .filter(type -> !type.isInterface() && !type.getModifiers().contains(
                com.tngtech.archunit.core.domain.JavaModifier.ABSTRACT))
            .map(type -> type.getPackageName().split("[.]service[.]")[1].split("[.]")[0]).toList())
            .as(contract.getName()).containsExactlyInAnyOrder("structured", "ddd", "fullpower"));
  }

  /** 同名、同字段、同类型的结果应直接复用，具有独立语义的领域投影可保留。 */
  @ArchTest
  static void applicationResultsReuseIdenticalContracts(JavaClasses classes) {
    Set<List<String>> contracts = classes.stream()
        .filter(type -> type.getPackageName().contains(".service.port.") && type.isRecord())
        .map(type -> signature(type.reflect())).collect(java.util.stream.Collectors.toSet());
    assertThat(classes.stream()
        .filter(type -> type.getPackageName().matches(".*[.]service[.](ddd|fullpower)[.]application[.].*"))
        .filter(type -> type.isRecord() && type.getSimpleName().endsWith("Result"))
        .filter(type -> contracts.contains(signature(type.reflect()))).toList())
        .as("与共享契约重复的应用层结果").isEmpty();
  }

  private static List<String> signature(Class<?> record) {
    List<String> fields = new java.util.ArrayList<>();
    fields.add(record.getSimpleName());
    Arrays.stream(record.getRecordComponents())
        .forEach(field -> fields.add(field.getName() + " " + field.getGenericType().getTypeName()));
    return fields;
  }

  /** 响应映射可复用，但 API 模块之间不能相互引用。 */
  @ArchTest
  static final ArchRule API_MODULES_ARE_ACYCLIC =
      slices().matching("com.rbac2.unified.api.(*)..").should().beFreeOfCycles();

  /** 结构化事务方法必须公开，写事务不得直接跨服务调用只读事务方法。 */
  @ArchTest
  static void structuredTransactionsRespectBoundaries(JavaClasses classes) {
    List<JavaMethod> methods = classes.stream()
        .filter(type -> type.getPackageName().contains(".service.structured."))
        .flatMap(type -> type.getMethods().stream())
        .filter(method -> method.isAnnotatedWith(Transactional.class)).toList();
    for (JavaMethod method : methods) {
      assertThat(method.getModifiers()).as(method.getFullName()).contains(JavaModifier.PUBLIC);
      if (method.getAnnotationOfType(Transactional.class).readOnly()) {
        continue;
      }
      assertThat(method.getMethodCallsFromSelf().stream()
          .filter(call -> !call.getTargetOwner().equals(method.getOwner()))
          .filter(call -> call.getTargetOwner().getSimpleName().matches("Structured.*Service"))
          .filter(call -> call.getTarget().resolveMember()
              .flatMap(target -> target.tryGetAnnotationOfType(Transactional.class))
              .map(Transactional::readOnly).orElse(false)).toList())
          .as("%s 跨服务调用了只读事务方法", method.getFullName()).isEmpty();
    }
  }

  /** 结构化服务共享授权读取，避免角色、审批和约束相互依赖。 */
  @ArchTest
  static final ArchRule STRUCTURED_MODULES_ARE_ACYCLIC =
      slices().matching("com.rbac2.unified.service.structured.(*)..").should().beFreeOfCycles();

  /** DDD 应用模块共享结果映射器时不得形成循环依赖。 */
  @ArchTest
  static final ArchRule DDD_APPLICATION_MODULES_ARE_ACYCLIC =
      slices().matching("com.rbac2.unified.service.ddd.application.(*)..").should().beFreeOfCycles();

  /** FullPower 的目录装配不能形成双向依赖。 */
  @ArchTest
  static final ArchRule FULLPOWER_APPLICATION_MODULES_ARE_ACYCLIC =
      slices().matching("com.rbac2.unified.service.fullpower.application.(*)..").should().beFreeOfCycles();
}
