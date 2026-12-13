package com.rbac2.unified.infrastructure.persistence;

import com.rbac2.unified.service.shared.ManagementFailure;
import java.sql.SQLException;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 仓储适配器共用的唯一约束识别工具：按约束名判断数据库错误属于哪一个唯一约束。
 *
 * <p>MySQL 的错误信息形如 {@code Duplicate entry ... for key 'sys_api.uq_api_route'}，H2 的错误信息带大写的索引名，
 * 因此统一转为小写后按约束名匹配。
 */
public final class UniqueConstraints {

  /** 应用编码、接口标识或路由重复时的统一提示，与 rbac1-structured 的兜底提示相同。 */
  public static final String GENERIC_DUPLICATE = "名称、应用标识、接口标识或路由已存在。";

  private static final int MYSQL_DUPLICATE_ENTRY = 1062;

  private static final String SQL_STATE_UNIQUE_VIOLATION = "23505";

  private UniqueConstraints() {}

  /**
   * 立即保存实体；若违反指定唯一索引，抛出「数据已存在」业务错误。
   *
   * <p>使用 saveAndFlush 让冲突在当前方法内暴露，而不是推迟到事务提交。
   *
   * @param repository 实体所属的 Mapper
   * @param entity 新建或已修改的实体
   * @param constraint 数据库唯一索引名，如 uq_role_name
   * @param detail 冲突时返回给前端的中文提示
   * @param <T> 实体类型
   * @return 保存后的实体
   */
  public static <T> T saveAndFlush(
      JpaRepository<T, ?> repository, T entity, String constraint, String detail) {
    try {
      return repository.saveAndFlush(entity);
    } catch (DataIntegrityViolationException error) {
      if (violated(error, constraint)) {
        throw new ManagementFailure(ManagementFailure.Reason.DUPLICATE, detail);
      }
      throw error;
    }
  }

  /**
   * 判断数据库错误是否由指定唯一约束引起。
   *
   * @param error 保存时抛出的完整性错误
   * @param constraintName 约束名，与 V1__init_rbac1.sql 一致
   * @return 唯一冲突与指定约束名匹配时为 true
   */
  public static boolean violated(DataIntegrityViolationException error, String constraintName) {
    Throwable cause = error.getMostSpecificCause();
    if (cause instanceof SQLException sql
        && sql.getErrorCode() != MYSQL_DUPLICATE_ENTRY
        && !SQL_STATE_UNIQUE_VIOLATION.equals(sql.getSQLState())) {
      return false;
    }
    return String.valueOf(cause.getMessage()).toLowerCase(Locale.ROOT)
        .contains(constraintName.toLowerCase(Locale.ROOT));
  }
}
