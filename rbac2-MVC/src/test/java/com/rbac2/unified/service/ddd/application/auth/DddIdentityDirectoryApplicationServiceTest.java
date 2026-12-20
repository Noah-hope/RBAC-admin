package com.rbac2.unified.service.ddd.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DDD 身份目录")
class DddIdentityDirectoryApplicationServiceTest {

  private final DepartmentRepository departments = mock(DepartmentRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final DddIdentityDirectoryApplicationService service =
      new DddIdentityDirectoryApplicationService(departments, users);
  private final Department root = Department.restore(1L, "学院", null);

  @Test
  @DisplayName("按直属上级和关键字分页，是否有下级始终以完整部门树为准")
  void listIdentityDepartments() {
    when(departments.findAll()).thenReturn(List.of(root, Department.restore(3L, "数学系", 1L),
        Department.restore(2L, "计算机系", 1L), Department.restore(4L, "教研室", 2L)));

    assertThat(service.listIdentityDepartments(new ListIdentityDepartmentsQuery(null, null, 1, 10)).items())
        .containsExactly(new IdentityDepartmentResult(1L, "1", "学院", null, true));
    PageResult<IdentityDepartmentResult> page =
        service.listIdentityDepartments(new ListIdentityDepartmentsQuery(1L, "系", 1, 1));
    assertThat(page.total()).isEqualTo(2);
    assertThat(page.items()).containsExactly(new IdentityDepartmentResult(2L, "2", "计算机系", 1L, true));
    assertThat(service.listIdentityDepartments(new ListIdentityDepartmentsQuery(9L, null, 1, 10)).items())
        .isEmpty();
  }

  @Test
  @DisplayName("部门目录为空时返回空页")
  void emptyDirectory() {
    when(departments.findAll()).thenReturn(List.of());
    assertThat(service.listIdentityDepartments(new ListIdentityDepartmentsQuery(null, null, 1, 10)))
        .isEqualTo(new PageResult<>(1, 10, 0, List.of()));
  }

  @Test
  @DisplayName("直属用户按姓名或账号匹配，不限制用户状态和角色")
  void listIdentityDepartmentUsers() {
    when(departments.findById(1L)).thenReturn(Optional.of(root));
    when(users.findByDepartmentIds(List.of(1L))).thenReturn(List.of(
        User.restore(1L, "alice", "小林", null, null, 1L, ResourceStatus.DISABLED, Set.of()),
        User.restore(2L, "bob", "Alice Chen", null, null, 1L, ResourceStatus.ACTIVE, Set.of(3L)),
        User.restore(3L, "carol", "小陈", null, null, 1L, ResourceStatus.ACTIVE, Set.of())));

    assertThat(service.listIdentityDepartmentUsers(1L, new ListIdentityDepartmentUsersQuery("ALI", 1, 10)).items())
        .extracting(IdentityDepartmentUserResult::no).containsExactly("alice", "bob");
  }
}
