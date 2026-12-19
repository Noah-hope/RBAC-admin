package com.rbac2.webflux;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 高频查询与鉴权工程的独立入口。 */
@SpringBootApplication
public class RbacWebFluxApplication {
  /** 启动响应式 HTTP 服务。 */
  public static void main(String[] args) {
    SpringApplication.run(RbacWebFluxApplication.class, args);
  }
}
