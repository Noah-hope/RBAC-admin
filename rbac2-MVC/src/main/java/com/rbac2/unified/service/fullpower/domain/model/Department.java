package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 部门聚合根。根部门仅由初始化过程建立。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Department {

  private final Long id;
  private String name;
  private Long parentId;

  @Getter(AccessLevel.NONE)
  private transient DepartmentDependencies dependencies;

  /** 装配部门仓储与操作授权。 */
  public Department attach(DepartmentDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 从已有数据恢复部门，允许根部门没有上级。 */
  public static Department restore(Long id, String name, Long parentId) {
    return new Department(id, name, parentId, null);
  }

  /** 在指定上级下新建部门。 */
  public static Department create(String name, Long parentId, DepartmentDependencies dependencies) {
    if (!dependencies.authorization().canAccessApi("createDepartment")) {
      throw BusinessException.forbidden("无权新增部门");
    }
    if (parentId == null) {
      throw BusinessException.conflict("不能创建第二个根部门");
    }
    dependencies.departments().findById(parentId).orElseThrow(() -> BusinessException.notFound("上级部门不存在"));
    return dependencies.departments().save(restore(null, name, parentId)).attach(dependencies);
  }

  /** 判断是否为根部门。 */
  public boolean isRoot() {
    return parentId == null;
  }

  /** 修改部门名称。 */
  private void rename(String name) {
    this.name = name;
  }

  /** 调整直属上级，校验通过后才修改原有关系。 */
  private void moveUnder(Long newParentId, DepartmentTree tree) {
    tree.ensureCanMove(id, newParentId);
    parentId = newParentId;
  }

  /** 根部门、有下级或仍有用户的部门不能删除。 */
  private void requireDeletable(DepartmentTree tree, boolean hasUsers) {
    if (isRoot()) {
      throw BusinessException.conflict("根部门不能删除");
    }
    if (!tree.childrenOf(id).isEmpty()) {
      throw BusinessException.conflict("请先调整下级部门");
    }
    if (hasUsers) {
      throw BusinessException.conflict("请先调出部门所属用户");
    }
  }

  /** 上级发生变化时才加载组织层级，名称与直属上级一起保存。 */
  public Department update(String newName, Long newParentId) {
    if (!dependencies.authorization().canAccessApi("updateDepartment")) {
      throw BusinessException.forbidden("无权修改部门");
    }
    if (!Objects.equals(parentId, newParentId)) {
      moveUnder(newParentId, new DepartmentTree(dependencies.departments().findAll()));
    }
    rename(newName);
    return dependencies.departments().save(this).attach(dependencies);
  }

  /** 获取关联事实，校验通过后删除当前部门。 */
  public void delete() {
    if (!dependencies.authorization().canAccessApi("deleteDepartment")) {
      throw BusinessException.forbidden("无权删除部门");
    }
    requireDeletable(new DepartmentTree(dependencies.departments().findAll()), dependencies.departments().hasUsers(id));
    dependencies.departments().delete(this);
  }
}
