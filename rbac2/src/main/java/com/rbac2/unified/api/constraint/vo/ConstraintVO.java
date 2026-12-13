package com.rbac2.unified.api.constraint.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;
import java.util.List;

/** 规则详情及错误响应共用的约束契约。 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConstraintVO(long id, String name, Type type, Relation relation, String status,
                           List<Member> members, Usage usage,
                           Member dependentMember, List<Member> prerequisiteMembers) {
  /** 列表中的规则概要。 */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Summary(long id, String name, Type type, Relation relation, String status,
                        Member dependentMember, List<Member> prerequisiteMembers) {}

  /** 角色或权限条目，权限附带应用信息。 */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Member(long id, String name, Long applicationId, String applicationName) {}

  /** 违反规则或占用名额的用户、角色。 */
  public record Subject(long id, String name) {}

  /** 名额统计与可分页的持有人。 */
  public record Usage(int limit, int used, PageVO<Subject> holders) {}

  /** 约束冲突及可见对象。 */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Violation(Long constraintId, String constraintName, Type type, Relation relation,
                          List<Long> memberIds, List<Long> presentMemberIds, Long dependentMemberId,
                          List<Long> missingPrerequisiteMemberIds,
                          List<Subject> subjects, Integer omittedSubjectCount, Integer limit, Integer actual) {}
}
