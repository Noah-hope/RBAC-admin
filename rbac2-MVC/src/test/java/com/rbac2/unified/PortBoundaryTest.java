package com.rbac2.unified;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.service.port.auth.PermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.result.IdentityCurrentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityUserResult;
import com.rbac2.unified.service.port.common.PermissionGrantResult;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.result.RoleAuthorizationResult;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 核对鉴权入口、查询默认值边界和日志中的身份信息。 */
class PortBoundaryTest {

  @Test
  @DisplayName("高频接口只包含四个接入操作，授权查询按用户与角色划分")
  void authorizationFollowsBusinessSubject() {
    assertThat(PermissionCheckUseCase.class.getDeclaredMethods()).extracting(Method::getName)
        .containsExactlyInAnyOrder("getIdentityCurrentUser", "checkIdentityPermission",
            "listApiAuthorities", "getApiAuthority");
    assertThat(UserUseCase.class.getDeclaredMethods()).extracting(Method::getName)
        .contains("getUserAuthorization", "getMyAuthorization", "previewMyAccess");
    assertThat(RoleUseCase.class.getDeclaredMethods()).extracting(Method::getName)
        .contains("getRoleAuthorization");
  }

  @Test
  @DisplayName("用户和本人共享用户授权结果，角色授权只返回权限明细")
  void authorizationResultsFollowSubject() throws NoSuchMethodException {
    assertThat(UserUseCase.class.getMethod("getUserAuthorization", Long.class, Long.class)
        .getReturnType()).isEqualTo(UserAuthorizationResult.class);
    assertThat(UserUseCase.class.getMethod("getMyAuthorization", Long.class).getReturnType())
        .isEqualTo(UserAuthorizationResult.class);
    assertThat(RoleUseCase.class.getMethod("getRoleAuthorization", Long.class, Long.class)
        .getReturnType()).isEqualTo(RoleAuthorizationResult.class);
    List<PermissionGrantResult> grants = List.of();
    UserAuthorizationResult user = new UserAuthorizationResult(
        List.of(new UserAuthorizationResult.AssignedRole(1L, "教师", true, true, true, false)), grants);
    assertThat(user.roles().getFirst().inheritedEffective()).isFalse();
    assertThat(user.permissions()).isEqualTo(new RoleAuthorizationResult(grants).permissions());
    assertThat(RoleAuthorizationResult.class.getRecordComponents()).hasSize(1);
  }

  @Test
  @DisplayName("业务查询接收已确定的是否包含下级部门标志")
  void includesChildrenIsPrimitive() throws NoSuchMethodException {
    assertThat(ListUsersQuery.class.getMethod("includeChildren").getReturnType())
        .isEqualTo(boolean.class);
  }

  @Test
  @DisplayName("输出用户资料和统一身份记录时隐藏姓名、账号及电话")
  void hidesPersonalDetails() {
    String name = "测试姓名";
    String account = "test-account";
    String phone = "13800000000";
    List<Object> records = List.of(
        new UpdateUserCommand(account, name, phone, 1L, true),
        new UserResult(1L, null, account, name, phone, 1L, List.of()),
        new IdentityCurrentUserResult("1", List.of(), List.of(), account, name),
        new IdentityUserResult("1", account, name),
        new IdentityDepartmentUserResult("1", account, name, 1L, "部门"),
        new ConstraintResult.Usage(1, List.of(new ConstraintResult.Holder(1L, name))));
    assertThat(records).allSatisfy(record ->
        assertThat(record.toString()).doesNotContain(account, name, phone));
  }
}
