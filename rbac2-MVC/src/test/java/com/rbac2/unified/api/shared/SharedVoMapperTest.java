package com.rbac2.unified.api.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbac2.unified.api.role.RoleVoMapper;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.api.shared.vo.PermissionGrantVO;
import com.rbac2.unified.api.user.UserVoMapper;
import com.rbac2.unified.api.user.vo.UserAuthorizationVO;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.PermissionGrantResult;
import com.rbac2.unified.service.port.common.RequestMethod;
import com.rbac2.unified.service.port.role.result.RoleAuthorizationResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 验证跨模块共用的响应映射。 */
class SharedVoMapperTest {

  @Test
  @DisplayName("分页映射保留总数、页码、每页条数和当前页顺序")
  void pageMetadataAndOrder() {
    PageResult<Long> page = new PageResult<>(3, 10, 22, List.of(8L, 3L));

    PageVO<String> response = PageVoMapper.toVO(page, Object::toString);

    assertThat(response).isEqualTo(new PageVO<>(3, 10, 22, List.of("8", "3")));
  }

  @Test
  @DisplayName("用户和角色授权都保留到同一来源角色的两条路径及关联接口")
  void authorizationPaths() {
    List<Long> first = List.of(1L, 2L, 4L);
    List<Long> second = List.of(1L, 3L, 4L);
    PermissionGrantResult grant = new PermissionGrantResult(
        5L, 6L, "课程", "查看", "course:view", true,
        List.of(new PermissionGrantResult.Source(4L, "教师", first),
            new PermissionGrantResult.Source(4L, "教师", second)),
        List.of(new PermissionGrantResult.AssociatedApi("listCourses", RequestMethod.GET, "/courses")));
    UserAuthorizationResult.AssignedRole role =
        new UserAuthorizationResult.AssignedRole(1L, "负责人", true, false, true, false);

    UserAuthorizationVO user = UserVoMapper.toVO(new UserAuthorizationResult(List.of(role), List.of(grant)));
    PermissionGrantVO expected = new PermissionGrantVO(
        5L, 6L, "课程", "查看", "course:view", true,
        List.of(new PermissionGrantVO.Source(4L, "教师", first),
            new PermissionGrantVO.Source(4L, "教师", second)),
        List.of(new PermissionGrantVO.AssociatedApi("listCourses", RequestMethod.GET, "/courses")));

    assertThat(user.roles()).containsExactly(
        new UserAuthorizationVO.AssignedRole(1L, "负责人", true, false, true, false));
    assertThat(user.permissions()).containsExactly(expected);
    assertThat(RoleVoMapper.toVO(new RoleAuthorizationResult(List.of(grant))).permissions())
        .containsExactly(expected);
  }
}
