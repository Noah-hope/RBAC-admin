package com.rbac2.unified.infrastructure.fullpower.auth;

import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows;
import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows.Account;
import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows.App;
import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationRows.Permission;
import com.rbac2.unified.service.fullpower.domain.model.ReactiveAccountAccess.Access;
import com.rbac2.unified.service.fullpower.domain.model.TokenAudience;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import reactor.core.publisher.Mono;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 验证响应式读取与共享授权规则对应用、菜单和按钮的生效判定一致。 */
class ReactivePermissionStateTest {
  @ParameterizedTest
  @CsvSource({
      "ACTIVE,ACTIVE,ACTIVE,true",
      "DISABLED,ACTIVE,ACTIVE,false",
      "ACTIVE,DISABLED,ACTIVE,false",
      "ACTIVE,ACTIVE,DISABLED,false"
  })
  void buttonDependsOnMenuAndApplication(String app, String menu, String button, boolean available) {
    ReactiveAuthorizationRows rows = mock(ReactiveAuthorizationRows.class);
    when(rows.account("token", "1")).thenReturn(Mono.just(new Account(1, "user", "用户", 1L, "", Set.of())));
    when(rows.application("course")).thenReturn(Mono.just(new App(1, "course", "课程", false, app)));
    when(rows.roles()).thenReturn(Mono.just(List.of()));
    when(rows.permissions(1)).thenReturn(Mono.just(List.of(
        new Permission(10, null, "课程", "course:view", "MENU", 1, menu),
        new Permission(11, 10L, "编辑", "course:edit", "BUTTON", 1, button))));
    when(rows.revision()).thenReturn(Mono.just(1L));

    Access access = new R2dbcAccessDirectory(rows).read("token", "1", new TokenAudience(List.of("course")), "course").block();
    assertThat(access.graph().permissions().get(11L).available()).isEqualTo(available);
  }
}
