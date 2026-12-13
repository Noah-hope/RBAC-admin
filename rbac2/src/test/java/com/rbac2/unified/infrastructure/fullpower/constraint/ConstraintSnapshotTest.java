package com.rbac2.unified.infrastructure.fullpower.constraint;

import static com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Relation.USER_ROLE;
import static com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Type.CARDINALITY;
import static com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule.Type.MUTUAL_EXCLUSION;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationRule;
import com.rbac2.unified.service.fullpower.domain.model.ResourceStatus;
import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 每轮写入后的校验独立加载数据，轮内多条规则共用同一份快照。 */
class ConstraintSnapshotTest {
  @Test
  void readsOneGraphPerValidation() {
    AuthorizationRuleRepository rules = mock(AuthorizationRuleRepository.class);
    JpaAuthorizationGraph graph = mock(JpaAuthorizationGraph.class);
    when(graph.load()).thenReturn(mock(JpaAuthorizationGraph.Graph.class));
    UserMapper users = mock(UserMapper.class);
    JpaConstraintAuthorizationGateway gateway = new JpaConstraintAuthorizationGateway(graph, mock(), mock(), mock(), users,
        mock(UserRoleMapper.class), mock(), mock());
    FullPowerAuthorizationChangesAdapter checks = new FullPowerAuthorizationChangesAdapter(rules, gateway);
    checks.validateAssignments(null);
    verifyNoInteractions(graph);
    when(rules.enabled(USER_ROLE)).thenReturn(List.of(
        AuthorizationRule.restore(1L, "人数", CARDINALITY, USER_ROLE, ResourceStatus.ACTIVE, List.of(1L), 3, null, null),
        AuthorizationRule.restore(2L, "互斥", MUTUAL_EXCLUSION, USER_ROLE, ResourceStatus.ACTIVE, List.of(1L, 2L), null, null, null)));
    checks.validateAssignments(null);
    checks.validateAssignments(null);
    verify(graph, times(2)).load();
    verify(users, times(2)).findAll();
  }
}
