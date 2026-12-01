package com.rbac.rbac1unified;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** RBAC1 共用后端的启动入口，业务用例由所选的 Service 实现提供。 */
@SpringBootApplication
public class RbacUnifiedApplication {

  /**
   * 启动 Spring Boot 应用。
   *
   * @param args 命令行参数，可覆盖配置项
   */
  public static void main(String[] args) {
    SpringApplication.run(RbacUnifiedApplication.class, args);
  }
}
