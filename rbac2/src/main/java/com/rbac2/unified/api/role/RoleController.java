package com.rbac2.unified.api.role;

import com.rbac2.unified.api.role.dto.RoleDTO;
import com.rbac2.unified.api.role.vo.RoleDetailsVO;
import com.rbac2.unified.api.role.vo.RoleSummaryVO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.hibernate.validator.constraints.CodePointLength;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;
import static com.rbac2.unified.api.shared.dto.Formats.MAX_ID;

/** 角色接口：角色的查询、新增、整体修改和删除，包括角色的上级继承关系和权限。 */
@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
public class RoleController {

  private final RoleUseCase roles;

  /** 分页查询角色，可按关键字和角色类型筛选。 */
  @GetMapping
  public PageVO<RoleSummaryVO> list(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Positive
      @Max(100)
      int pageSize,
      @RequestParam(defaultValue = "")
      @CodePointLength(max = 100)
      String keyword,
      @RequestParam(required = false)
      @jakarta.validation.constraints.Pattern(regexp = "BUSINESS|TOTAL_ADMIN|DEPARTMENT_ADMIN")
      String roleType) {
    return SharedApiMapper.toVO(roles.list(actor, new ListRolesQuery(page, pageSize, keyword, roleType)), RoleApiMapper::toVO);
  }

  /** 新增角色，成功返回 201。 */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public RoleDetailsVO create(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @Valid
      @RequestBody
      RoleDTO request) {
    return RoleApiMapper.toVO(roles.create(actor, RoleApiMapper.toCommand(request)));
  }

  /** 查询角色详情。 */
  @GetMapping("/{roleId}")
  public RoleDetailsVO get(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long roleId) {
    return RoleApiMapper.toVO(roles.get(actor, roleId));
  }

  /** 用请求内容整体替换角色的名称、描述、继承的角色和权限。 */
  @PutMapping("/{roleId}")
  public RoleDetailsVO update(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long roleId,
      @Valid
      @RequestBody
      RoleDTO request) {
    return RoleApiMapper.toVO(roles.update(actor, roleId, RoleApiMapper.toCommand(request)));
  }

  /** 删除角色，成功返回 204。 */
  @DeleteMapping("/{roleId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long roleId) {
    roles.delete(actor, roleId);
  }
}
