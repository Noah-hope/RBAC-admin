package com.rbac2.unified.api.app;

import com.rbac2.unified.api.app.dto.ApplicationCreateDTO;
import com.rbac2.unified.api.app.dto.ApplicationUpdateDTO;
import com.rbac2.unified.api.app.vo.ApplicationPermissionsVO;
import com.rbac2.unified.api.app.vo.ApplicationVO;
import com.rbac2.unified.api.permission.PermissionApiMapper;
import com.rbac2.unified.api.permission.dto.PermissionCreateDTO;
import com.rbac2.unified.api.permission.dto.PermissionUpdateDTO;
import com.rbac2.unified.api.permission.vo.PermissionVO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;
import static com.rbac2.unified.api.shared.dto.Formats.MAX_ID;

/** 应用与权限点接口：维护接入的业务应用，以及每个应用下的权限树。 */
@RestController
@RequestMapping("/api/v1/applications")
@RequiredArgsConstructor
public class ApplicationController {

  private final ApplicationUseCase applications;

  /** 分页查询应用。 */
  @GetMapping
  public PageVO<ApplicationVO> list(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Positive
      @Max(100)
      int pageSize) {
    return SharedApiMapper.toVO(applications.list(actor, new ListApplicationsQuery(page, pageSize)), AppApiMapper::toVO);
  }

  /** 接入新应用，成功返回 201。 */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApplicationVO create(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @Valid
      @RequestBody
      ApplicationCreateDTO request) {
    return AppApiMapper.toVO(applications.create(actor, AppApiMapper.toCommand(request)));
  }

  /** 修改应用名称或启停状态。应用编码创建后不可修改。 */
  @PatchMapping("/{applicationId}")
  public ApplicationVO update(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long applicationId,
      @Valid
      @RequestBody
      ApplicationUpdateDTO request) {
    return AppApiMapper.toVO(applications.update(actor, applicationId, AppApiMapper.toCommand(request)));
  }

  /** 返回应用下完整的权限树，一次返回不分页。 */
  @GetMapping("/{applicationId}/permissions")
  public ApplicationPermissionsVO permissionTree(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long applicationId) {
    return AppApiMapper.toVO(applications.permissionTree(actor, applicationId));
  }

  /** 在应用下新增权限点，成功返回 201。 */
  @PostMapping("/{applicationId}/permissions")
  @ResponseStatus(HttpStatus.CREATED)
  public PermissionVO createPermission(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long applicationId,
      @Valid
      @RequestBody
      PermissionCreateDTO request) {
    return PermissionApiMapper.toVO(applications.createPermission(actor, applicationId, PermissionApiMapper.toCommand(request)));
  }

  /** 修改权限点，只修改请求中出现的字段。 */
  @PatchMapping("/{applicationId}/permissions/{permissionId}")
  public PermissionVO updatePermission(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long applicationId,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long permissionId,
      @Valid
      @RequestBody
      PermissionUpdateDTO request) {
    return PermissionApiMapper.toVO(applications.updatePermission(actor, applicationId, permissionId, PermissionApiMapper.toCommand(request)));
  }

  /** 查询单个权限点；权限点必须属于路径中的应用。 */
  @GetMapping("/{applicationId}/permissions/{permissionId}")
  public PermissionVO getPermission(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      long applicationId,
      @PathVariable
      @Positive
      long permissionId) {
    return PermissionApiMapper.toVO(applications.getPermission(actor, applicationId, permissionId));
  }
}
