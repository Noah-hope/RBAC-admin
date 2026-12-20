package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.AuditLog;
import java.time.Instant;
import java.util.List;

/** 接入应用的操作日志仓储，只允许追加和查询。 */
public interface AuditLogRepository {

  /** 首次保存时分配日志编号。同一应用重复提交相同请求编号时，返回原日志并保留原快照。 */
  AuditLog save(AuditLog value);

  /**
   * 仅查询指定应用提交的外部日志，所有筛选条件同时生效。
   * 页码从 1 开始，按操作时间倒序排列，时间相同时按日志编号倒序排列。
   */
  LogPage findByApplicationId(Long applicationId, Filter filter, long page, int pageSize);

  /**
   * 按操作时的账号或姓名、对象摘要做子串匹配，按用户 ID 精确匹配。
   * 时间范围包含两个端点，未提供的条件不参与筛选。
   */
  record Filter(String actor, Long actorId, String target, Instant from, Instant to) {
    /** 避免输出操作人资料和查询内容。 */
    @Override
    public String toString() {
      return "Filter[已隐藏]";
    }
  }

  /** 全部匹配的日志总数和当前页的历史记录。 */
  record LogPage(long total, List<AuditLog> items) {
    /** 保留只读的查询结果和原有顺序。 */
    public LogPage {
      items = List.copyOf(items);
    }
  }
}
