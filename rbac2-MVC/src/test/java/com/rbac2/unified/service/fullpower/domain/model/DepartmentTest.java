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
import com.rbac2.unified.service.port.department.DepartmentUsageGateway;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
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
  private final DepartmentUsageGateway usage = mock(DepartmentUsageGateway.class);
  private final DepartmentDependencies dependencies = new DepartmentDependencies(repository, usage);

  @BeforeEach
  void setUp() {
    nodes.forEach(node -> node.attach(dependencies));
    when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
  }

  @Test
  @DisplayName("新部门必须有上级，创建对象时不分配标识也不写入仓储")
  void create() {
    rejected(() -> Department.create("新系", null), ErrorCode.CONFLICT);
    Department created = Department.create("新系", 1L);
    assertThat(created.getId()).isNull();
    assertThat(created.getName()).isEqualTo("新系");
    assertThat(created.getParentId()).isEqualTo(1L);
    verifyNoInteractions(repository);
  }

  @Test
  @DisplayName("BE-R4c-04 上级不存在时，新部门拒绝保存")
  void rejectMissingParentOnCreate() {
    Department created = Department.create("新系", 9L).attach(dependencies);
    rejected(created::save, ErrorCode.NOT_FOUND);
    verify(repository).findById(9L);
    verify(repository, never()).save(any());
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
    verify(repository, never()).findById(any());
  }

  @Test
  @DisplayName("删除前检查根部门、下级和用户，仅合法时调用删除")
  void deletion() {
    when(repository.findAll()).thenReturn(nodes);
    when(usage.hasUsers(3L)).thenReturn(true, false);
    rejected(root::delete, ErrorCode.CONFLICT);
    rejected(cs::delete, ErrorCode.CONFLICT);
    rejected(lab::delete, ErrorCode.CONFLICT);
    verify(repository, never()).delete(any());
    lab.delete();
    verify(repository).delete(lab);
    verify(repository, never()).findById(any());
  }
}
