package com.rbac2.unified.api.app;

import com.rbac2.unified.api.app.dto.CreateApplicationDTO;
import com.rbac2.unified.api.app.dto.UpdateApplicationDTO;
import com.rbac2.unified.api.app.vo.ApplicationVO;
import com.rbac2.unified.api.shared.dto.StatusChangeDTO;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** 接入应用管理入口。 */
@RestController
@RequestMapping("/api/v1/applications")
@RequiredArgsConstructor
public class ApplicationController {
  private final ApplicationUseCase applications;

  /** 返回全部应用，包含停用项。 */
  @ApiPermission("listApplications")
  @GetMapping
  public List<ApplicationVO> listApplications() {
    List<ApplicationResult> results = applications.listApplications();
    return results.stream().map(ApplicationApiMapper::toVO).toList();
  }

  /** 【GRASP 13.9 防止变化】登记应用统一调用 {@code ApplicationUseCase}。切换实现时，入口仍按原约定转换请求和响应。 */
  @ApiPermission("createApplication")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApplicationVO createApplication(
      @Valid
      @RequestBody
      CreateApplicationDTO input) {
    CreateApplicationCommand command = ApplicationApiMapper.toCommand(input);
    ApplicationResult result = applications.createApplication(command);
    return ApplicationApiMapper.toVO(result);
  }

  /** 查看应用详情。 */
  @ApiPermission("getApplication")
  @GetMapping("/{applicationId}")
  public ApplicationVO getApplication(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId) {
    ApplicationResult result = applications.getApplication(applicationId);
    return ApplicationApiMapper.toVO(result);
  }

  /** 修改应用名称。 */
  @ApiPermission("updateApplication")
  @PutMapping("/{applicationId}")
  public ApplicationVO updateApplication(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @Valid
      @RequestBody
      UpdateApplicationDTO input) {
    String name = input.name();
    ApplicationResult result = applications.updateApplication(applicationId, name);
    return ApplicationApiMapper.toVO(result);
  }

  /** 启用或停用应用。 */
  @ApiPermission("changeApplicationStatus")
  @PatchMapping("/{applicationId}/status")
  public ApplicationVO changeApplicationStatus(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @Valid
      @RequestBody
      StatusChangeDTO input) {
    ResourceStatus status = input.status();
    ApplicationResult result = applications.changeApplicationStatus(applicationId, status);
    return ApplicationApiMapper.toVO(result);
  }

  /** 删除应用。 */
  @ApiPermission("deleteApplication")
  @DeleteMapping("/{applicationId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteApplication(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId) {
    applications.deleteApplication(applicationId);
  }
}
