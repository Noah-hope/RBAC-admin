package com.rbac.rbac1unified.service;

import com.rbac.rbac1unified.vo.IdentityDepartmentUserVO;
import com.rbac.rbac1unified.vo.IdentityDepartmentVO;
import com.rbac.rbac1unified.vo.IdentityUserVO;
import com.rbac.rbac1unified.vo.PageVO;

/** IdentityDirectoryService 的共用用例契约，由结构化和 DDD 实现分别提供。 */
public interface IdentityDirectoryService {
  /** 分页查询根部门或指定部门的直接下级。 */
  PageVO<IdentityDepartmentVO> departments(
      long actorId, String application, Long parentId, String keyword, int page, int pageSize);

  /** 查找指定部门的启用用户，搜索范围仅限该部门。 */
  PageVO<IdentityDepartmentUserVO> departmentUsers(
      long actorId, String application, long departmentId, String keyword, int page, int pageSize);

  /** 按统一身份 ID 读取一个仍可用于选人的组织账号。 */
  IdentityUserVO user(long actorId, String application, long userId);
}
