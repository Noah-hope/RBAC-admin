package com.rbac2.unified.service.ddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ddd 部门组织")
class DepartmentTest {

  private final Department root = Department.restore(1L, "学院", null);
  private final Department cs = Department.restore(2L, "计算机系", 1L);
  private final Department lab = Department.restore(3L, "教研室", 2L);
  private final Department math = Department.restore(4L, "数学系", 1L);
  private final List<Department> nodes = List.of(lab, root, cs, math);
  private final DepartmentTree tree = new DepartmentTree(nodes);

  @Test
  @DisplayName("身份目录按直属上级筛选，关键字忽略大小写匹配部门名称或编号")
  void matchesQuery() {
    Department team = Department.restore(123L, "Java 组", 2L);
    assertThat(root.matchesQuery(null, null)).isTrue();
    assertThat(team.matchesQuery(null, null)).isFalse();
    assertThat(team.matchesQuery(1L, "Java")).isFalse();
    assertThat(team.matchesQuery(2L, "")).isTrue();
    assertThat(team.matchesQuery(2L, "AVA")).isTrue();
    assertThat(team.matchesQuery(2L, "23")).isTrue();
    assertThat(team.matchesQuery(2L, "其他")).isFalse();
  }

  @Test
  @DisplayName("部门树区分有直属下级的部门、叶子部门和不存在的部门")
  void hasChildren() {
    assertThat(tree.hasChildren(1L)).isTrue();
    assertThat(tree.hasChildren(2L)).isTrue();
    assertThat(tree.hasChildren(3L)).isFalse();
    rejected(() -> tree.hasChildren(9L), ErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("BE-R5a-02/03/04 未指定部门时查全部管理范围，指定后才按需包含下级")
  void userQueryScope() {
    assertThat(tree.userQueryScope(1L, null, false)).containsExactlyInAnyOrder(1L, 2L, 3L, 4L);
    assertThat(tree.userQueryScope(2L, null, false)).containsExactlyInAnyOrder(2L, 3L);
    assertThat(tree.userQueryScope(2L, 2L, false)).containsExactly(2L);
    assertThat(tree.userQueryScope(1L, 2L, true)).containsExactlyInAnyOrder(2L, 3L);
  }

  @Test
  @DisplayName("BE-R5a-05 查询用户时区分管理范围外的部门和不存在的部门")
  void rejectInvalidUserQueryScope() {
    rejected(() -> tree.userQueryScope(2L, 4L, false), ErrorCode.FORBIDDEN);
    rejected(() -> tree.userQueryScope(2L, 1L, true), ErrorCode.FORBIDDEN);
    rejected(() -> tree.userQueryScope(2L, 9L, true), ErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("直属下级与完整子树不同，管理范围包含自身，调动须同时覆盖两端")
  void scope() {
    assertThat(tree.childrenOf(1L)).extracting(Department::getId).containsExactlyInAnyOrder(2L, 4L);
    assertThat(tree.childrenOf(3L)).isEmpty();
    assertThat(tree.subtreeOf(1L)).containsExactlyInAnyOrder(1L, 2L, 3L, 4L);
    assertThat(tree.subtreeOf(2L)).containsExactlyInAnyOrder(2L, 3L);
    assertThat(tree.covers(2L, 2L)).isTrue();
    assertThat(tree.covers(2L, 3L)).isTrue();
    assertThat(tree.covers(2L, 1L)).isFalse();
    assertThat(tree.covers(2L, 4L)).isFalse();
    assertThat(tree.covers(2L, 3L, 4L)).isFalse();
    assertThat(tree.covers(2L, 4L, 3L)).isFalse();
    assertThat(tree.covers(1L, 4L, 3L)).isTrue();
  }

  @Test
  @DisplayName("不允许第二个根、孤立部门或断开的环")
  void invalidTree() {
    rejected(() -> new DepartmentTree(List.of(root, Department.restore(5L, "另一根", null))), ErrorCode.CONFLICT);
    rejected(() -> new DepartmentTree(List.of(root, lab)), ErrorCode.CONFLICT);
    rejected(() -> new DepartmentTree(List.of(root, lab, Department.restore(2L, "系", 3L))), ErrorCode.CONFLICT);
  }

  @Test
  @DisplayName("BE-R4d-01/02、BE-R4e-01/07/08 比较直属上级，区分仅改名和调整上级")
  void parentChanged() {
    assertThat(root.parentChanged(null)).isFalse();
    assertThat(lab.parentChanged(2L)).isFalse();
    assertThat(lab.parentChanged(1L)).isTrue();
    assertThat(lab.parentChanged(null)).isTrue();
    assertThat(root.parentChanged(2L)).isTrue();
  }

  @Test
  @DisplayName("拒绝移动根、创建第二个根、移到自己或后代及不存在的上级")
  void invalidMove() {
    rejected(() -> tree.ensureCanMove(1L, 2L), ErrorCode.CONFLICT);
    rejected(() -> tree.ensureCanMove(2L, null), ErrorCode.CONFLICT);
    rejected(() -> tree.ensureCanMove(2L, 2L), ErrorCode.CONFLICT);
    rejected(() -> tree.ensureCanMove(1L, 3L), ErrorCode.CONFLICT);
    rejected(() -> tree.ensureCanMove(2L, 3L), ErrorCode.CONFLICT);
    rejected(() -> tree.ensureCanMove(2L, 9L), ErrorCode.NOT_FOUND);
    rejected(() -> tree.ensureCanMove(9L, 1L), ErrorCode.NOT_FOUND);
  }

  private void rejected(Runnable action, ErrorCode code) {
    assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
        error -> assertThat(error.errorCode()).isEqualTo(code));
  }

  @Test
  @DisplayName("新建必须指定存在的上级，移动后重新加载的树反映新范围")
  void change() {
    rejected(() -> Department.create("系", null, tree), ErrorCode.CONFLICT);
    rejected(() -> Department.create("系", 9L, tree), ErrorCode.NOT_FOUND);
    assertThat(Department.create("系", 1L, tree).getParentId()).isEqualTo(1L);
    root.rename("新学院");
    assertThat(root.getName()).isEqualTo("新学院");
    rejected(() -> cs.moveUnder(3L, tree), ErrorCode.CONFLICT);
    assertThat(cs.getParentId()).isEqualTo(1L);
    lab.moveUnder(4L, tree);
    assertThat(new DepartmentTree(nodes).covers(4L, 3L)).isTrue();
    assertThat(tree.covers(4L, 3L)).isFalse();
  }

  @Test
  @DisplayName("只有没有用户的非根叶子部门可以删除")
  void deletion() {
    rejected(() -> root.requireDeletable(new DepartmentTree(List.of(root)), false), ErrorCode.CONFLICT);
    rejected(() -> cs.requireDeletable(tree, false), ErrorCode.CONFLICT);
    rejected(() -> lab.requireDeletable(tree, true), ErrorCode.CONFLICT);
    lab.requireDeletable(tree, false);
  }
}
