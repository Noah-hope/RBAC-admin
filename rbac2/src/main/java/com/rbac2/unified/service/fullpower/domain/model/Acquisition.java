package com.rbac2.unified.service.fullpower.domain.model;

/** 权限来自直接配置、继承或两者。 */
public enum Acquisition {
  DIRECT, INHERITED, BOTH;

  /** 仅对已经生效的权限判断其来源。 */
  public static Acquisition of(boolean direct, boolean inherited) {
    if (!direct) return INHERITED;
    return inherited ? BOTH : DIRECT;
  }
}
