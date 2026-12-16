package com.rbac2.unified;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 权限管理工程的 Spring MVC 入口。 */
@SpringBootApplication
public class RbacMvcApplication {

  /** 启动权限管理工程。 */
  public static void main(String[] args) {
    SpringApplication.run(RbacMvcApplication.class, args);
  }
}
