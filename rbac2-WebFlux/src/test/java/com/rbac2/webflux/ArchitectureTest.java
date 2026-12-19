package com.rbac2.webflux;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.webflux.service.port.auth.PermissionCheckUseCase;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** 对源码依赖方向和四条用例的响应式边界进行回归检查。 */
class ArchitectureTest {
  private static final Path ROOT = Path.of("src/main/java/com/rbac2/webflux");

  @Test
  @DisplayName("业务层独立于基础设施，入口只持有目录，领域对象不引用 Spring")
  void boundaries() throws IOException {
    try (Stream<Path> paths = Files.walk(ROOT)) {
      List<Path> files = paths.filter(path -> path.toString().endsWith(".java")).toList();
      assertThat(files).isNotEmpty();
      for (Path path : files) {
        String source = Files.readString(path);
        String name = ROOT.relativize(path).toString().replace('\\', '/');
        assertThat(source).as(name).doesNotContain("jakarta.persistence", "org.springframework.jdbc",
            "java.sql.", ".block(", ".blockFirst(", ".blockLast(", ".subscribe(", ".join()",
            "ThreadLocal", "com.rbac2.unified", "import org.springframework.data.redis.core.StringRedisTemplate;");
        if (name.startsWith("service/")) {
          assertThat(source).as(name).doesNotContain(".infrastructure.", ".webflux.api.", "org.springframework.data");
        }
        if (name.contains("/domain/") || name.startsWith("service/port/")) {
          assertThat(source).as(name).doesNotContain("org.springframework.", ".fullpower.application.");
        }
        if (name.startsWith("api/")) {
          assertThat(source).as(name).doesNotContain(".fullpower.", ".infrastructure.");
        }
        if (name.endsWith("ApplicationService.java")) {
          assertThat(source).as(name).contains("CatalogService")
              .doesNotContain("Dependencies", "Repository", "Gateway", ".attach(");
        }
        if (name.endsWith("R2dbcRepository.java")) {
          assertThat(source).as(name).doesNotContain("CrudRepository", "@Modifying", "DELETE ", "UPDATE ", "INSERT ");
        }
      }
    }
  }

  @Test
  @DisplayName("四个用例均返回可缓存的单个结果，当前身份不由公开参数传入")
  void contracts() {
    Method[] operations = PermissionCheckUseCase.class.getDeclaredMethods();
    assertThat(operations).hasSize(4);
    for (Method operation : operations) {
      assertThat(operation.getReturnType()).isEqualTo(Mono.class);
      assertThat(operation.getParameterTypes()).allMatch(type -> type == String.class);
    }
  }
}
