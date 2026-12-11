package com.rbac2.unified.architecture;

import com.rbac2.unified.service.port.auth.ReactivePermissionCheckUseCase;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

/** 验证共用层不依赖具体实现，领域对象只通过端口协作。 */
@AnalyzeClasses(
    packages = "com.rbac2.unified",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ServiceDependencyTest {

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
}
