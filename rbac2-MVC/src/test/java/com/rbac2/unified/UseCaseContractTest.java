package com.rbac2.unified;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.auth.result.AuthenticatedSessionResult;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.SimpleMetadataReaderFactory;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** 检查三套业务实现共享的入口，避免接口按实现重复定义。 */
class UseCaseContractTest {

  @Test
  @DisplayName("权限管理工程的业务入口是独立的同步接口，操作名唯一")
  void sharedEntryPoints() throws Exception {
    assertThat(operations()).contains("login", "logout", "authenticate", "getIdentityCurrentUser",
        "checkIdentityPermission", "listApiAuthorities", "getApiAuthority");
  }

  @Test
  @DisplayName("应用列表无查询参数，直接返回接入应用列表")
  void listsAllApplications() throws NoSuchMethodException {
    Method method = ApplicationUseCase.class.getMethod("listApplications");
    assertThat(method.getReturnType()).isEqualTo(List.class);
    ParameterizedType result = (ParameterizedType) method.getGenericReturnType();
    assertThat(result.getActualTypeArguments()).containsExactly(ApplicationResult.class);
  }

  @Test
  @DisplayName("会话认证保留身份结果作为输出")
  void authenticationReturnsIdentity() throws NoSuchMethodException {
    assertThat(SessionUseCase.class.getMethod("authenticate", String.class).getReturnType())
        .isEqualTo(AuthenticatedSessionResult.class);
  }

  @Test
  @DisplayName("MVC 用例覆盖双工程契约的全部操作，仅会话认证为内部入口")
  void matchesOpenApi() throws Exception {
    Path contract = Path.of("../docs/03-api/RBAC2-双工程.openapi.yaml");
    Assumptions.assumeTrue(Files.exists(contract), "单独构建工程时未携带仓库设计文档");
    Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
    Map<?, ?> document;
    try (InputStream input = Files.newInputStream(contract)) {
      document = yaml.load(input);
    }
    Map<?, ?> paths = (Map<?, ?>) document.get("paths");
    Set<String> expected = new HashSet<>();
    for (Object path : paths.values()) {
      for (Object value : ((Map<?, ?>) path).values()) {
        if (value instanceof Map<?, ?> operation && operation.get("operationId") instanceof String id) {
          assertThat(expected.add(id)).as("重复操作 %s", id).isTrue();
        }
      }
    }
    expected.add("authenticate");
    assertThat(operations()).containsExactlyInAnyOrderElementsOf(expected);
  }

  /** 扫描编译后的共享接口，检查重复入口及实现依赖。 */
  private Set<String> operations() throws Exception {
    PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
    Resource[] ports = resolver.getResources("classpath*:com/rbac2/unified/service/port/**/*UseCase.class");
    assertThat(ports).isNotEmpty();
    SimpleMetadataReaderFactory metadata = new SimpleMetadataReaderFactory();
    Set<String> operations = new HashSet<>();
    for (Resource port : ports) {
      Class<?> type = Class.forName(metadata.getMetadataReader(port).getClassMetadata().getClassName());
      assertThat(type.isInterface()).isTrue();
      for (Method method : type.getDeclaredMethods()) {
        assertThat(method.getParameterTypes()).as(method.toGenericString())
            .doesNotContain(AuthenticatedSessionResult.class);
        assertThat(operations.add(method.getName())).as(method.getName()).isTrue();
        assertThat(method.toGenericString()).doesNotContain(
            "reactor.", "org.springframework.", ".infrastructure.", ".structured.", ".ddd.", ".fullpower.");
      }
    }
    return operations;
  }
}
