package com.rbac2.unified.api.app;

import com.rbac2.unified.api.app.dto.CreateApplicationDTO;
import com.rbac2.unified.api.app.vo.ApplicationVO;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 应用模块的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApplicationApiMapper {

  /** 将请求转换为应用创建命令。 */
  public static CreateApplicationCommand toCommand(CreateApplicationDTO input) {
    return new CreateApplicationCommand(
        input.name(), input.code());
  }

  /** 将用例结果转换为响应。 */
  public static ApplicationVO toVO(ApplicationResult result) {
    return new ApplicationVO(result.id(), result.status(), result.name(), result.code());
  }
}
