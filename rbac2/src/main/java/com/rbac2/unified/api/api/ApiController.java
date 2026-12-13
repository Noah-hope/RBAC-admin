package com.rbac2.unified.api.api;

import com.rbac2.unified.api.api.dto.ApiDTO;
import com.rbac2.unified.api.api.dto.ApiUpdateDTO;
import com.rbac2.unified.api.api.vo.ApiVO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;

/** 接口登记：维护某个应用下的后端接口（方法、路由和接口标识），供接口级权限检查使用。 */
@RestController
@RequestMapping("/api/v1/applications/{applicationId}/apis")
@RequiredArgsConstructor
public class ApiController {

  private final ApiUseCase apis;

  /** 分页查询应用下的接口，可按关键字筛选。 */
  @GetMapping
  public PageVO<ApiVO> list(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      long applicationId,
      @RequestParam(defaultValue = "")
      @Size(max = 100)
      String keyword,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Min(1)
      @Max(100)
      int pageSize) {
    return SharedApiMapper.toVO(apis.list(actor, new ListApisQuery(applicationId, keyword, page, pageSize)), ApiApiMapper::toVO);
  }

  /** 在应用下登记新接口，成功返回 201。 */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiVO create(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      long applicationId,
      @Valid
      @RequestBody
      ApiDTO input) {
    return ApiApiMapper.toVO(apis.create(actor, applicationId, ApiApiMapper.toCommand(input)));
  }

  /** 修改已登记的接口，只修改请求中出现的字段。 */
  @PatchMapping("/{apiId}")
  public ApiVO update(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      long applicationId,
      @PathVariable
      @Positive
      long apiId,
      @Valid
      @RequestBody
      ApiUpdateDTO input) {
    return ApiApiMapper.toVO(apis.update(actor, applicationId, apiId, ApiApiMapper.toCommand(input)));
  }

  /** 删除已登记的接口，成功返回 204。 */
  @DeleteMapping("/{apiId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      long applicationId,
      @PathVariable
      @Positive
      long apiId) {
    apis.delete(actor, applicationId, apiId);
  }
}
