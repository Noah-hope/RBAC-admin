package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.dto.ConstraintDTO;
import com.rbac.rbac1unified.entity.ConstraintRule.Relation;
import com.rbac.rbac1unified.entity.ConstraintRule.Type;
import com.rbac.rbac1unified.vo.ConstraintVO;
import com.rbac.rbac1unified.vo.PageVO;

/** 授权约束管理的接口适配端口。 */
public interface ConstraintService {
  PageVO<ConstraintVO.Summary> list(SessionUser actor, Type type, Relation relation,
      String status, int page, int pageSize);

  ConstraintVO get(SessionUser actor, long id, int page, int pageSize);

  ConstraintVO save(SessionUser actor, Long id, ConstraintDTO input);

  ConstraintVO changeStatus(SessionUser actor, long id, String status);

  void delete(SessionUser actor, long id);
}
