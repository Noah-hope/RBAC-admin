package com.rbac2.unified.infrastructure.fullpower.constraint;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.service.fullpower.application.constraint.AuthorizationConstraintChecks;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.State;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRuleRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import static com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Relation.USER_ROLE;
import static com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Type.CARDINALITY;
import static com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationRule.Type.MUTUAL_EXCLUSION;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 每轮写入后的校验独立加载数据，轮内多条规则共用同一份快照。 */
class ConstraintSnapshotTest {
  @Test
  void readsOneGraphPerValidation() {
    AuthorizationRuleRepository rules = mock(AuthorizationRuleRepository.class);
    JpaAuthorizationGraph graph = mock(JpaAuthorizationGraph.class);
    when(graph.load()).thenReturn(mock(JpaAuthorizationGraph.Graph.class));
    UserMapper users = mock(UserMapper.class);
    var gateway = new JpaConstraintAuthorizationGateway(graph, mock(), mock(), mock(), users,
        mock(UserRoleMapper.class), mock(), mock());
    var checks = new AuthorizationConstraintChecks(rules, gateway);
    checks.validateAssignments(null);
    verifyNoInteractions(graph);
    when(rules.enabled(USER_ROLE)).thenReturn(List.of(
        new State(1L, "人数", CARDINALITY, USER_ROLE, true, List.of(1L), 3, null),
        new State(2L, "互斥", MUTUAL_EXCLUSION, USER_ROLE, true, List.of(1L, 2L), null, null)));
    checks.validateAssignments(null);
    checks.validateAssignments(null);
    verify(graph, times(2)).load();
    verify(users, times(2)).findAll();
  }
}
