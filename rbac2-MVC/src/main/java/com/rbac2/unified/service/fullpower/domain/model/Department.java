package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Locale;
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

  /** 日常新增只能创建下级部门，根部门由初始化过程建立。 */
  public static Department create(String name, Long parentId) {
    if (parentId == null) {
      throw BusinessException.conflict("不能创建第二个根部门");
    }
    return restore(null, name, parentId);
  }

  /** 判断是否为根部门。 */
  public boolean isRoot() {
    return parentId == null;
  }

  /** 未指定上级时只匹配根部门，关键字忽略大小写匹配部门名称或编号。 */
  public boolean matchesQuery(Long requestedParentId, String keyword) {
    if (!Objects.equals(parentId, requestedParentId)) {
      return false;
    }
    if (keyword == null || keyword.isEmpty()) {
      return true;
    }
    String normalized = keyword.toLowerCase(Locale.ROOT);
    return name.toLowerCase(Locale.ROOT).contains(normalized) || id.toString().contains(normalized);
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
    if (tree.hasChildren(id)) {
      throw BusinessException.conflict("请先调整下级部门");
    }
    if (hasUsers) {
      throw BusinessException.conflict("请先调出部门所属用户");
    }
  }

  /** 上级发生变化时才加载组织层级，名称与直属上级一起保存。 */
  public Department update(String newName, Long newParentId) {
    if (!Objects.equals(parentId, newParentId)) {
      moveUnder(newParentId, new DepartmentTree(dependencies.departments().findAll()));
    }
    rename(newName);
    return save();
  }

  /** 新增时先确认上级存在，保存后为返回的部门装配协作者。 */
  public Department save() {
    if (id == null) {
      dependencies.departments().findById(parentId)
          .orElseThrow(() -> BusinessException.notFound("上级部门不存在"));
    }
    return dependencies.departments().save(this).attach(dependencies);
  }

  /** 获取关联事实，校验通过后删除当前部门。 */
  public void delete() {
    requireDeletable(new DepartmentTree(dependencies.departments().findAll()),
        dependencies.usageGateway().hasUsers(id));
    dependencies.departments().delete(this);
  }
}
