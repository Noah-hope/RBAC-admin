package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 部门负责保存组织变更并记录审计。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Department {
  private final Long id;
  private final String name;
  private final Long parentId;

  @Getter(AccessLevel.NONE)
  private transient DepartmentDependencies dependencies;

  /** 还原持久化状态，仓储传入空依赖，加载后由目录装配。 */
  public static Department restore(
      Long id,
      String name,
      Long parentId,
      DepartmentDependencies dependencies) {
    return new Department(id, name, parentId, dependencies);
  }

  /** 在当前用例内绑定协作端口。 */
  public Department attach(DepartmentDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 创建待登记的部门。 */
  public static Department create(String name, Long parentId, DepartmentDependencies dependencies) {
    return new Department(null, name, parentId, dependencies);
  }

  /** 总管理员在指定上级下新建部门。 */
  public Department register(SessionUser actor) {
    actor.requireTotalAdmin();
    Department parent = parentId == null ? null : dependencies.departments().find(parentId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "部门不存在。"));
    Department saved = dependencies.departments().save(this);
    record(actor, "新增部门", saved, "上级为" + label(parent));
    return saved;
  }

  /** 在整次修改一起提交前检查新上级，防止形成循环。 */
  public Department update(SessionUser actor, String name, boolean parentProvided, Long parentId) {
    if (name == null && !parentProvided) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写部门名称或上级部门。");
    }
    Department revised = new Department(id, name == null ? this.name : name,
        parentProvided ? parentId : this.parentId, dependencies);
    String nextName = revised.name();
    Long nextParent = revised.parentId();
    List<String> changes = new ArrayList<>();
    if (!nextName.equals(this.name)) {
      changes.add("名称从「" + this.name + "」改为「" + nextName + "」");
    }
    if (!Objects.equals(nextParent, this.parentId)) {
      Department target = dependencies.tree().parent(nextParent);
      dependencies.tree().requireAcyclic(id, target);
      changes.add("上级从" + label(dependencies.tree().parent(this.parentId)) + "改为" + label(target));
    }
    if (changes.isEmpty()) {
      return this;
    }
    Department saved = dependencies.departments().save(revised);
    record(actor, "修改部门", saved, String.join("，", changes));
    return saved;
  }

  private String label(Department department) {
    return department == null ? "顶层" : "「" + department.name() + "」";
  }

  private void record(SessionUser actor, String action, Department department, String detail) {
    dependencies.audit().recordGlobal(actor, action, detail, new Target("DEPARTMENT", department.id(), department.name()));
  }

  /** 在读取受保护资源前校验总管理员身份。 */
  public static void requireManagement(SessionUser actor) {
    actor.requireTotalAdmin();
  }
}
