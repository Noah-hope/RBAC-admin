package com.rbac2.unified.api.constraint;

import com.rbac2.unified.api.constraint.dto.ConstraintDTO;
import com.rbac2.unified.api.constraint.vo.ConstraintVO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.service.port.constraint.command.SaveConstraintCommand;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import com.rbac2.unified.service.shared.Cooccurrence;
import java.util.List;
import java.util.function.Function;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class ConstraintApiMapper {

  private ConstraintApiMapper() {}

  /** 将已校验的请求转换为SaveConstraint用例命令。 */
  public static SaveConstraintCommand toCommand(ConstraintDTO request) {
    return new SaveConstraintCommand(
        request.name(),
        request.type(),
        request.relation(),
        request.status(),
        request.memberIds() == null ? List.of() : request.memberIds(),
        request.limit(),
        request.dependentMemberId() == null ? null
            : new Cooccurrence(request.dependentMemberId(), request.prerequisiteMemberIds()));
  }

  /** 将Constraint用例结果转换为 HTTP 响应。 */
  public static ConstraintVO toVO(ConstraintResult result) {
    if (result == null) {
      return null;
    }
    return new ConstraintVO(
        result.id(),
        result.name(),
        result.type(),
        result.relation(),
        result.status(),
        mapList(result.members(), item -> toVO(item)),
        toVO(result.usage()),
        toVO(result.dependentMember()),
        mapList(result.prerequisiteMembers(), ConstraintApiMapper::toVO));
  }

  /** 将Summary用例结果转换为 HTTP 响应。 */
  public static ConstraintVO.Summary toVO(ConstraintResult.Summary result) {
    if (result == null) {
      return null;
    }
    return new ConstraintVO.Summary(
        result.id(),
        result.name(),
        result.type(),
        result.relation(),
        result.status(),
        toVO(result.dependentMember()),
        mapList(result.prerequisiteMembers(), ConstraintApiMapper::toVO));
  }

  /** 将Member用例结果转换为 HTTP 响应。 */
  public static ConstraintVO.Member toVO(ConstraintResult.Member result) {
    if (result == null) {
      return null;
    }
    return new ConstraintVO.Member(
        result.id(),
        result.name(),
        result.applicationId(),
        result.applicationName());
  }

  /** 将Subject用例结果转换为 HTTP 响应。 */
  public static ConstraintVO.Subject toVO(ConstraintResult.Subject result) {
    if (result == null) {
      return null;
    }
    return new ConstraintVO.Subject(
        result.id(),
        result.name());
  }

  /** 将Usage用例结果转换为 HTTP 响应。 */
  public static ConstraintVO.Usage toVO(ConstraintResult.Usage result) {
    if (result == null) {
      return null;
    }
    return new ConstraintVO.Usage(
        result.limit(),
        result.used(),
        SharedApiMapper.toVO(result.holders(), item -> toVO(item)));
  }

  /** 将Violation用例结果转换为 HTTP 响应。 */
  public static ConstraintVO.Violation toVO(ConstraintResult.Violation result) {
    if (result == null) {
      return null;
    }
    return new ConstraintVO.Violation(
        result.constraintId(),
        result.constraintName(),
        result.type(),
        result.relation(),
        result.memberIds(),
        result.presentMemberIds(),
        result.dependentMemberId(),
        result.missingPrerequisiteMemberIds(),
        mapList(result.subjects(), item -> toVO(item)),
        result.omittedSubjectCount(),
        result.limit(),
        result.actual());
  }


  /** 映射列表中的对象并保留未提供的可选列表。 */
  private static <R, V> List<V> mapList(List<R> items, Function<R, V> mapper) {
    return items == null ? null : items.stream().map(mapper).toList();
  }

}
