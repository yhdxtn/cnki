# 平台升级与回滚

## 数据库

生产升级从已应用 V1–V5 的 MySQL 8 开始。V6 增加项目语言、模板和写作要求、附件、章节版本及演示内容。V7 增加开题生成与修改任务。V8 扩充题录字段和幂等导入标识。V9 增加后台设置、审计和模型调用记录。V10 增加文献与项目的关联。V11 增加可保存的资料整合稿。V12 增加论文建议、独立润色、演示和讲稿的后台任务，任务结果保留七天。已有报告、章节、记录和订单保留原 ID 与原金额。Flyway 按版本依次运行，不应手工修改已有迁移。

全新安装使用空数据库，先启动 Java 完成 Flyway，再执行 `accounts/schema.sql`。生产使用独立的数据库及 SMTP 配置、模型密钥和支付密钥。配置键见 [环境变量示例](../backend/.env.example)。

JDBC 使用 `connectionTimeZone=%2B08:00&forceConnectionTimeZoneToSession=true`，让驱动与 MySQL 连接采用同一时区。升级时用这两项替换旧的 `serverTimezone` 参数，保留同一地址、库名和其他参数。队列租约以 MySQL 连接的数据库时间为准。

## 发布

用 Java 21 执行 `mvn package`，用 Node 22.12 以上版本在前端执行 `npm ci`、`npm run test:library` 和 `npm run build`。生产前端以同域 `/api` 调用。将准备好的发布目录上传到 `/opt/cnki-academic/` 下独立目录。发布目录由 root 持有，权限为 0700。以 root 执行 `python3 release.py publish /opt/cnki-academic/<发布目录>`。

发布目录包含 `app.jar`、`accounts.php`、`web/` 和 `release.py`。`web/` 中的 `index.html` 与 `home.html` 引用同一构建，分别准备与原文一致的 gzip。脚本校验 PHP 与 Nginx，备份数据库和现有入口文件，启动 Java 运行迁移，再切换 PHP 和静态资源，保留旧哈希文件。检查首页、文献中心、开题报告入口及服务健康状态。

## 回滚

以 root 执行 `python3 release.py rollback /opt/cnki-academic/<发布目录>`，恢复备份中的应用、PHP 和静态入口。脚本保留新增表和迁移历史，以免删除发布后写入的数据。旧版 Java 在回滚期间接受更高版本的迁移历史，下一次发布会移除该临时设置。数据库完整备份位于该发布目录的 `backup/database.sql.gz`，如需恢复到发布前时间点，应在维护窗口先恢复到独立库验证，并处理发布以来新增的订单和用户数据。
