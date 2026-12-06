# JaCoCo 覆盖率测试操作指南

助教第一阶段现场检查使用，所有命令均在**仓库根目录**的 macOS 终端执行。测试使用内嵌 H2 与临时密钥，**无需启动 MySQL**；使用 `clean test` 会清空旧构建并现场生成最新 HTML 报告。

## 现场执行命令

一条命令运行两个 Profile 的共享验收用例及各自的业务回归测试。

```bash
mvn -f rbac1-unified/pom.xml clean test && open rbac1-unified/target/site/jacoco/index.html
```

执行成功后打开一份合并报告。已缓存 Maven 依赖时可使用 `mvn -o -f rbac1-unified/pom.xml clean test` 离线运行。

## 报告查看说明

| 项目 | 说明 |
| --- | --- |
| `Total`（表尾） | 当前模块整体覆盖率汇总 |
| `Missed Instructions` / `Cov.` | 指令覆盖率（最常用总览指标） |
| `Missed Branches` / `Cov.` | 分支覆盖率（`if` / `switch` 等条件分支） |
| 点进包与类源码 | 绿色为完全覆盖，黄色为分支部分覆盖，红色为未覆盖 |
| 排除项 | 仅在 `pom.xml` 中排除了编译期自动生成的 `cn/edu/xmu/clonefactory/**`，未排除任何业务源码 |
