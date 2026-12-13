package com.rbac2.unified.api.user;

import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.api.user.vo.IdentityDepartmentUserVO;
import com.rbac2.unified.api.user.vo.IdentityDepartmentVO;
import com.rbac2.unified.api.user.vo.IdentityUserVO;
import com.rbac2.unified.service.port.auth.SessionUseCase;
import com.rbac2.unified.service.port.user.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.user.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import static com.rbac2.unified.api.auth.SessionController.APPLICATION_HEADER;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;
import static com.rbac2.unified.api.auth.SessionInterceptor.AUDIENCE;
import static com.rbac2.unified.api.shared.dto.Formats.MAX_ID;

/** 面向接入系统的统一身份目录，只返回部门选择和用户选择所需的字段。 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class IdentityDirectoryController {

  private final IdentityDirectoryUseCase directory;
  private final SessionUseCase sessions;

  /** 查询根部门或指定部门的直接下级部门。 */
  @GetMapping("/departments")
  public PageVO<IdentityDepartmentVO> departments(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestAttribute(AUDIENCE)
      List<String> audience,
      @RequestParam(required = false)
      @Positive
      @Max(MAX_ID)
      Long parentId,
      @RequestParam(defaultValue = "")
      @Size(max = 100)
      String keyword,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Positive
      @Max(100)
      int pageSize,
      @RequestHeader(value = APPLICATION_HEADER, required = false)
      String application) {
    return SharedApiMapper.toVO(directory.departments(actor.id(), new ListIdentityDepartmentsQuery(sessions.applicationContext(audience, application), parentId, keyword, page, pageSize)), UserApiMapper::toVO);
  }

  /** 分页查询指定部门下的启用账号，不递归到该部门的下级部门。 */
  @GetMapping("/departments/{departmentId}/users")
  public PageVO<IdentityDepartmentUserVO> departmentUsers(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestAttribute(AUDIENCE)
      List<String> audience,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long departmentId,
      @RequestParam(defaultValue = "")
      @Size(max = 100)
      String keyword,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Positive
      @Max(100)
      int pageSize,
      @RequestHeader(value = APPLICATION_HEADER, required = false)
      String application) {
    return SharedApiMapper.toVO(directory.departmentUsers(actor.id(), new ListIdentityDepartmentUsersQuery(sessions.applicationContext(audience, application), departmentId, keyword, page, pageSize)), UserApiMapper::toVO);
  }

  /** 按统一身份 ID 查询单个组织用户。 */
  @GetMapping("/users/{userId}")
  public IdentityUserVO user(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestAttribute(AUDIENCE)
      List<String> audience,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long userId,
      @RequestHeader(value = APPLICATION_HEADER, required = false)
      String application) {
    return UserApiMapper.toVO(directory.user(actor.id(), sessions.applicationContext(audience, application), userId));
  }
}
