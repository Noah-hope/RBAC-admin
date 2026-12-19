package com.rbac2.unified.service.fullpower.application.department;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.service.fullpower.domain.collaboration.DepartmentDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.DepartmentUsageGateway;
import com.rbac2.unified.service.fullpower.domain.model.Department;
import com.rbac2.unified.service.fullpower.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FullPower 部门目录")
class DepartmentCatalogServiceTest {
  private final DepartmentRepository departments = mock(DepartmentRepository.class);
  private final DepartmentCatalogService catalog = new DepartmentCatalogService(
      new DepartmentDependencies(departments, mock(DepartmentUsageGateway.class)));
  private final ConfigureDepartmentCommand command = new ConfigureDepartmentCommand("新系", 1L);

  @Test
  @DisplayName("目录只加载一次，装配后的部门可直接改名并保存自身")
  void loadAndUpdate() {
    Department cs = Department.restore(2L, "计算机系", 1L);
    when(departments.findById(2L)).thenReturn(Optional.of(cs));
    when(departments.save(cs)).thenReturn(cs);
    assertThat(catalog.load(2L).update("新系", 1L).getName()).isEqualTo("新系");
    verify(departments).findById(2L);
    verify(departments).save(cs);
    verifyNoMoreInteractions(departments);
  }

  @Test
  @DisplayName("上级不存在时不保存，在已有上级下创建后返回仓储分配的标识")
  void requireParentBeforeSaving() {
    assertThatThrownBy(() -> catalog.createDepartment(command))
        .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    verify(departments, never()).save(any());

    when(departments.findById(1L)).thenReturn(Optional.of(Department.restore(1L, "学院", null)));
    Department saved = Department.restore(5L, "新系", 1L);
    when(departments.save(any())).thenReturn(saved);
    assertThat(catalog.createDepartment(command)).isSameAs(saved);
    verify(departments).save(any());
  }
}
