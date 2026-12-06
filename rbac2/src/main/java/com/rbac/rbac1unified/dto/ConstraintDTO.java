package com.rbac.rbac1unified.dto;

import static com.rbac.rbac1unified.dto.Formats.MAX_ID;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rbac.rbac1unified.entity.ConstraintRule.Relation;
import com.rbac.rbac1unified.entity.ConstraintRule.Type;
import jakarta.validation.constraints.*;
import java.util.HashSet;
import java.util.List;
import org.hibernate.validator.constraints.CodePointLength;

/** 新建或完整替换规则的输入。 */
public record ConstraintDTO(
    @NotBlank @CodePointLength(max = 24) String name,
    @NotNull Type type,
    @NotNull Relation relation,
    @NotBlank @Pattern(regexp = "ACTIVE|DISABLED") String status,
    @NotEmpty List<@NotNull @Positive @Max(MAX_ID) Long> memberIds,
    @PositiveOrZero Integer limit) {

  /** 三种规则共有的成员唯一性与各自的数量要求。 */
  @JsonIgnore
  @AssertTrue
  public boolean isValidSelection() {
    if (type == null || memberIds == null || new HashSet<>(memberIds).size() != memberIds.size()) {
      return false;
    }
    return type.countsHolders()
        ? memberIds.size() == 1 && limit != null
        : memberIds.size() >= 2 && limit == null;
  }
}
