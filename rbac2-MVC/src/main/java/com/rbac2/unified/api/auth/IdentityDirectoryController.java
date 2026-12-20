package com.rbac2.unified.api.auth;

import com.rbac2.unified.api.auth.vo.IdentityDepartmentUserVO;
import com.rbac2.unified.api.auth.vo.IdentityDepartmentVO;
import com.rbac2.unified.api.auth.vo.IdentityUserVO;
import com.rbac2.unified.api.shared.PageApiMapper;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityUserResult;
import com.rbac2.unified.service.port.common.PageResult;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 身份认证与接入应用查询入口。 */
@RestController
@RequiredArgsConstructor
public class IdentityDirectoryController {
  private final IdentityDirectoryUseCase useCase;

  /** 逐级查询部门。 */
  @ApiPermission("listIdentityDepartments")
  @GetMapping("/auth/departments")
  public PageVO<IdentityDepartmentVO> listIdentityDepartments(
      @RequestParam(required = false)
      @Positive(message = "parentId 必须大于 0")
      Long parentId,
      @RequestParam(required = false)
      @Size(min = 1, max = 128, message = "keyword 长度须为 {min} 至 {max} 个字符")
      String keyword,
      @RequestParam(defaultValue = "1")
      @Positive(message = "page 必须大于 0")
      long page,
      @RequestParam(defaultValue = "20")
      @Positive(message = "pageSize 必须大于 0")
      @Max(value = 100, message = "pageSize 不能超过 {value}")
      int pageSize) {
    ListIdentityDepartmentsQuery query = AuthApiMapper.toListIdentityDepartmentsQuery(parentId, keyword, page, pageSize);
    PageResult<IdentityDepartmentResult> result = useCase.listIdentityDepartments(query);
    return PageApiMapper.toVO(result, AuthApiMapper::toVO);
  }

  /** 查询部门直属用户。 */
  @ApiPermission("listIdentityDepartmentUsers")
  @GetMapping("/auth/departments/{departmentId}/users")
  public PageVO<IdentityDepartmentUserVO> listIdentityDepartmentUsers(
      @PathVariable
      @Positive(message = "departmentId 必须大于 0")
      Long departmentId,
      @RequestParam(required = false)
      @Size(min = 1, max = 128, message = "keyword 长度须为 {min} 至 {max} 个字符")
      String keyword,
      @RequestParam(defaultValue = "1")
      @Positive(message = "page 必须大于 0")
      long page,
      @RequestParam(defaultValue = "20")
      @Positive(message = "pageSize 必须大于 0")
      @Max(value = 100, message = "pageSize 不能超过 {value}")
      int pageSize) {
    ListIdentityDepartmentUsersQuery query = AuthApiMapper.toListIdentityDepartmentUsersQuery(keyword, page, pageSize);
    PageResult<IdentityDepartmentUserResult> result = useCase.listIdentityDepartmentUsers(departmentId, query);
    return PageApiMapper.toVO(result, AuthApiMapper::toVO);
  }

  /** 查询统一身份用户。 */
  @ApiPermission("lookupIdentityUser")
  @GetMapping("/auth/users/{userId}")
  public IdentityUserVO lookupIdentityUser(
      @PathVariable
      @Positive(message = "userId 必须大于 0")
      Long userId) {
    IdentityUserResult result = useCase.lookupIdentityUser(userId);
    return AuthApiMapper.toVO(result);
  }
}
