package com.rbac.rbac1unified.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** 验证共用层不依赖具体实现，DDD 领域对象不依赖 Web、Spring 或数据层。 */
@AnalyzeClasses(
    packages = "com.rbac.rbac1unified",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ServiceDependencyTest {

  /** Web 与持久化层不能直接依赖任一套 Service 实现。 */
  @ArchTest
  static final ArchRule SHARED_LAYERS_ARE_PROFILE_INDEPENDENT =
      noClasses()
          .that().resideInAnyPackage("..controller..", "..mapper..", "..entity..", "..dto..", "..vo..")
          .should().dependOnClassesThat().resideInAnyPackage("..service.ddd..", "..service.structured..");

  /** 领域规则只依赖自身领域类型和语言基础类型，不依赖聚合组装或持久化技术。 */
  @ArchTest
  static final ArchRule DOMAIN_IS_PURE =
      noClasses()
          .that().resideInAPackage("..service.ddd.domain..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "org.springframework..", "jakarta.persistence..", "cn.edu.xmu.clonefactory..",
              "..controller..", "..entity..", "..mapper..", "..dto..", "..vo..",
              "..service.ddd.application..", "..service.ddd.data..", "..service.structured..");

  /** DDD 应用服务通过领域仓储和应用端口使用数据。 */
  @ArchTest
  static final ArchRule APPLICATION_DOES_NOT_TOUCH_PERSISTENCE =
      noClasses()
          .that().resideInAPackage("..service.ddd.application..")
          .should().dependOnClassesThat().resideInAnyPackage(
              "..entity..", "..mapper..", "..service.ddd.data..", "..service.ddd.reactive..",
              "..service.structured..", "jakarta.persistence..", "org.springframework.data..");
}
