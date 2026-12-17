package com.rbac2.unified.service.fullpower.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("fullpower 部门组织")
class DepartmentTest {

  private final Department root = Department.restore(1L, "学院", null);
  private final Department cs = Department.restore(2L, "计算机系", 1L);
  private final Department lab = Department.restore(3L, "教研室", 2L);
  private final Department math = Department.restore(4L, "数学系", 1L);
  private final List<Department> nodes = List.of(lab, root, cs, math);
  private final DepartmentTree tree = new DepartmentTree(nodes);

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

  private final DepartmentRepository repository = mock(DepartmentRepository.class);
  private final Authorization authorization = mock(Authorization.class);
  private final DepartmentDependencies dependencies = new DepartmentDependencies(repository, authorization);

  @Test
  @DisplayName("部门写操作必须先授权，拒绝时不访问仓储也不修改对象")
  void denied() {
    List<String> operations = new ArrayList<>();
    DepartmentDependencies denied = new DepartmentDependencies(repository, operation -> {
      operations.add(operation);
      throw BusinessException.forbidden(operation);
    });
    cs.attach(denied);
    rejected(() -> Department.create("新系", 1L, denied), ErrorCode.FORBIDDEN);
    rejected(() -> cs.update("更名", 4L), ErrorCode.FORBIDDEN);
    rejected(cs::delete, ErrorCode.FORBIDDEN);
    assertThat(cs.getName()).isEqualTo("计算机系");
    assertThat(cs.getParentId()).isEqualTo(1L);
    assertThat(operations).containsExactly("createDepartment", "updateDepartment", "deleteDepartment");
    verifyNoInteractions(repository);
  }

  @BeforeEach
  void attach() {
    nodes.forEach(node -> node.attach(dependencies));
    org.mockito.Mockito.lenient().when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
  }

  @Test
  @DisplayName("创建时检查上级，返回仓储分配标识后的部门")
  void create() {
    when(repository.findById(1L)).thenReturn(java.util.Optional.of(root));
    rejected(() -> Department.create("新系", null, dependencies), ErrorCode.CONFLICT);
    rejected(() -> Department.create("新系", 9L, dependencies), ErrorCode.NOT_FOUND);
    verify(repository, never()).save(any());
    Department saved = Department.restore(5L, "新系", 1L);
    when(repository.save(any())).thenReturn(saved);
    assertThat(Department.create("新系", 1L, dependencies)).isSameAs(saved);
  }

  @Test
  @DisplayName("移动失败不改名也不保存，合法变更只保存一次")
  void update() {
    when(repository.findAll()).thenReturn(nodes);
    rejected(() -> cs.update("新系", 3L), ErrorCode.CONFLICT);
    assertThat(cs.getName()).isEqualTo("计算机系");
    assertThat(cs.getParentId()).isEqualTo(1L);
    verify(repository, never()).save(any());
    cs.update("新系", 4L);
    verify(repository).save(cs);
    assertThat(cs.getParentId()).isEqualTo(4L);
    assertThat(cs.getName()).isEqualTo("新系");
    root.update("新学院", null);
    verify(repository).save(root);
  }

  @Test
  @DisplayName("删除前检查根部门、下级和用户，仅合法时调用删除")
  void deletion() {
    when(repository.findAll()).thenReturn(nodes);
    when(repository.hasUsers(3L)).thenReturn(true, false);
    rejected(() -> root.delete(), ErrorCode.CONFLICT);
    rejected(() -> cs.delete(), ErrorCode.CONFLICT);
    rejected(() -> lab.delete(), ErrorCode.CONFLICT);
    verify(repository, never()).delete(any());
    lab.delete();
    verify(repository).delete(lab);
  }
}
