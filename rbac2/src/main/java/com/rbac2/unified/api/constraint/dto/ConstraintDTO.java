package com.rbac2.unified.api.constraint.dto;

import static com.rbac2.unified.api.shared.dto.Formats.MAX_ID;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;
import jakarta.validation.constraints.*;
import java.util.HashSet;
import java.util.List;
import org.hibernate.validator.constraints.CodePointLength;

/** 新建或完整替换规则的输入。 */
public record ConstraintDTO(
    @NotBlank
    @CodePointLength(max = 24)
    String name,
    @NotNull
    Type type,
    @NotNull
    Relation relation,
    @NotBlank
    @Pattern(regexp = "ACTIVE|DISABLED")
    String status,
    List<@NotNull @Positive @Max(MAX_ID) Long> memberIds,
    @PositiveOrZero
    Integer limit,
    @Positive
    @Max(MAX_ID)
    Long dependentMemberId,
    List<@NotNull @Positive @Max(MAX_ID) Long> prerequisiteMemberIds) {

  /** 三种规则共有的成员唯一性与各自的数量要求。 */
  @JsonIgnore
  @AssertTrue
  public boolean isValidSelection() {
    if (type == Type.CO_OCCURRENCE) {
      return memberIds == null && limit == null && dependentMemberId != null
          && prerequisiteMemberIds != null && !prerequisiteMemberIds.isEmpty()
          && new HashSet<>(prerequisiteMemberIds).size() == prerequisiteMemberIds.size()
          && !prerequisiteMemberIds.contains(dependentMemberId);
    }
    if (type == null || dependentMemberId != null || prerequisiteMemberIds != null
        || memberIds == null || new HashSet<>(memberIds).size() != memberIds.size()) {
      return false;
    }
    return type == Type.CARDINALITY
        ? memberIds.size() == 1 && limit != null
        : memberIds.size() >= 2 && limit == null;
  }
}
