package com.rbac2.unified.service.fullpower.domain.request;

import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.APPROVED;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.REJECTED;
import static com.rbac2.unified.service.fullpower.domain.request.RequestWorkflow.requirePending;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.request.RoleRequestRepository.Parent;
import com.rbac2.unified.service.fullpower.domain.request.RoleRequestRepository.Request;
import com.rbac2.unified.service.fullpower.domain.role.RoleConfiguration.Draft;
import com.rbac2.unified.service.fullpower.domain.role.RoleConfiguration;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Snapshot;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import lombok.RequiredArgsConstructor;

/** 角色创建申请保留提交时的继承快照，批准时按最新授权关系重新验证。 */
@RequiredArgsConstructor
public final class RoleCreationRequests {
  private final RoleRequestRepository requests;

  /** 校验后保存快照，不创建实际角色。 */
  public Request submit(long applicant, Draft draft, Snapshot snapshot) {
    RoleHierarchy hierarchy = new RoleHierarchy(snapshot);
    hierarchy.validateNew(draft.newRole());
    List<Parent> parents = draft.parents().stream().map(id -> new Parent(id, hierarchy.require(id).name())).toList();
    return requests.submit(applicant, draft.name(), draft.description(), draft.permissions(), parents);
  }

  /** 申请仅向申请人和总管理员可见。 */
  public Request visibleTo(SessionUser actor, long id) {
    Request request = require(id);
    if (!actor.totalAdmin() && request.applicant() != actor.id()) {
      throw missing();
    }
    return request;
  }

  /** 只有实际创建成功才能记录批准，拒绝时保留原申请快照。 */
  public Request review(SessionUser actor, long id, String decision, Draft draft, RoleConfiguration roles) {
    requirePending(require(id).status());
    if ("APPROVE".equals(decision)) {
      long created = roles.create(actor, draft);
      return requests.finish(id, actor.id(), APPROVED, created);
    }
    return requests.finish(id, actor.id(), REJECTED, null);
  }

  private Request require(long id) {
    return requests.find(id).orElseThrow(this::missing);
  }

  private ManagementFailure missing() {
    return new ManagementFailure(NOT_FOUND, "申请不存在。");
  }
}
