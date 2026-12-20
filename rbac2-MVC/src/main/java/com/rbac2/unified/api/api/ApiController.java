package com.rbac2.unified.api.api;

import com.rbac2.unified.api.api.dto.ConfigureApiDTO;
import com.rbac2.unified.api.api.vo.ApiVO;
import com.rbac2.unified.api.shared.PageApiMapper;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.RequestMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 接口管理入口。 */
@RestController
@RequiredArgsConstructor
public class ApiController {
  private final ApiUseCase useCase;

  /** 查询接口列表。 */
  @ApiPermission("listApis")
  @GetMapping("/api/v1/applications/{applicationId}/apis")
  public PageVO<ApiVO> listApis(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @RequestParam(required = false)
      @Size(min = 1, max = 128, message = "keyword 长度须为 {min} 至 {max} 个字符")
      String keyword,
      @RequestParam(required = false)
      @Positive(message = "permissionId 必须大于 0")
      Long permissionId,
      @RequestParam(required = false)
      RequestMethod httpMethod,
      @RequestParam(defaultValue = "1")
      @Positive(message = "page 必须大于 0")
      long page,
      @RequestParam(defaultValue = "20")
      @Positive(message = "pageSize 必须大于 0")
      @Max(value = 100, message = "pageSize 不能超过 {value}")
      int pageSize) {
    ListApisQuery query = ApiApiMapper.toListApisQuery(keyword, permissionId, httpMethod, page, pageSize);
    PageResult<ApiResult> result = useCase.listApis(applicationId, query);
    return PageApiMapper.toVO(result, ApiApiMapper::toVO);
  }

  /** 新增接口。 */
  @ApiPermission("createApi")
  @PostMapping("/api/v1/applications/{applicationId}/apis")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiVO createApi(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @Valid
      @RequestBody
      ConfigureApiDTO input) {
    ConfigureApiCommand command = ApiApiMapper.toCommand(input);
    ApiResult result = useCase.createApi(applicationId, command);
    return ApiApiMapper.toVO(result);
  }

  /** 查询接口详情。 */
  @ApiPermission("getApi")
  @GetMapping("/api/v1/applications/{applicationId}/apis/{apiId}")
  public ApiVO getApi(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @PathVariable
      @Positive(message = "apiId 必须大于 0")
      Long apiId) {
    ApiResult result = useCase.getApi(applicationId, apiId);
    return ApiApiMapper.toVO(result);
  }

  /** 修改接口。 */
  @ApiPermission("updateApi")
  @PutMapping("/api/v1/applications/{applicationId}/apis/{apiId}")
  public ApiVO updateApi(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @PathVariable
      @Positive(message = "apiId 必须大于 0")
      Long apiId,
      @Valid
      @RequestBody
      ConfigureApiDTO input) {
    ConfigureApiCommand command = ApiApiMapper.toCommand(input);
    ApiResult result = useCase.updateApi(applicationId, apiId, command);
    return ApiApiMapper.toVO(result);
  }

  /** 删除接口。 */
  @ApiPermission("deleteApi")
  @DeleteMapping("/api/v1/applications/{applicationId}/apis/{apiId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteApi(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @PathVariable
      @Positive(message = "apiId 必须大于 0")
      Long apiId) {
    useCase.deleteApi(applicationId, apiId);
  }
}
