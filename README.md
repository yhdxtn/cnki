# cnki.help 学术写作与演示平台

[cnki.help](https://cnki.help/) 提供邮箱验证码注册、开题报告、论文工作台、文献管理与答辩演示。用户使用自己的邮箱注册网站账号，验证码从 `noreply@cnki.help` 发出。开题报告每篇 ¥19.90，包含一次初稿生成和后续保存、查看与导出。写作模型通过服务端配置调用，当前默认模型为 `gpt-6-luna`。

## 项目结构

| 路径 | 内容 |
| --- | --- |
| `frontend/` | Vue 3、TypeScript 和 Element Plus 前端 |
| `backend/` | Java 21、Spring Boot、JPA 和 Flyway，提供项目与写作接口 |
| `accounts/` | PHP 注册、登录、会话、管理员鉴权和验证码邮件，以及网站账号表结构 |
| `deploy/` | 线上 Nginx、PHP-FPM 和 systemd 配置参考，含外置配置示例 |
| `docker-compose.yml` | 原项目的本地开发 MySQL 服务 |

管理后台位于 `/admin`，Java 要求经 Nginx 注入的管理员身份。Java 服务默认监听回环地址。请仅通过受信任的 Nginx 入口公开 API，Nginx 覆盖来自客户端的 `X-Cnki-Owner`。

积分最低充值 ¥10，每元 10 积分。片段修改排除 Unicode White_Space 后按 Unicode 码点计算，1–2000 字 10 积分，2001–3000 字 30 积分，3001–4000 字 50 积分，之后每 1000 字增加 20 积分。成功完成时一起保存结果、版本与积分扣减。历史订单以各订单创建时的金额为准。

## 构建

后端使用 JDK 21 和 Maven。在 `backend/` 执行：

```sh
mvn package
```

前端在 `frontend/` 构建。生产站点使用同域 `/api`：

```sh
npm ci
VITE_API_BASE_URL=/api npm run build
```

PowerShell 中先执行 `$env:VITE_API_BASE_URL='/api'`，再执行 `npm run build`。线上这一版使用 Node.js 24、Vite 7 构建。

## 运行配置

1. 在 MySQL 8 准备 UTF-8 `cnki_academic` 库，字符集使用 `utf8mb4`。全新安装先在空库启动 Spring Boot，让 Flyway 建立表结构和迁移历史，再在同一数据库执行 `accounts/schema.sql`。已有生产库保留 Flyway 历史，可直接升级。PHP 数据库用户 `cnki_accounts@localhost` 需要网站账号表的 SELECT、INSERT 权限，以及验证码表的 SELECT、INSERT、UPDATE、DELETE 权限。
2. 按 `backend/.env.example` 设置 `/etc/cnki-academic.env`。systemd 单元读取其中的数据库凭据和模型配置，并运行 `/opt/cnki-academic/app.jar`。
3. 将 `accounts/` 的三个 PHP 文件放到 `/opt/cnki-academic/`。按 `deploy/examples/` 创建 `/etc/cnki-accounts/config.php` 和 `verification.php`，填入本机对应的值。账号服务使用 `cnkiweb` 用户和 `/var/lib/cnki-accounts` 会话目录。
4. 验证码通过本机 Postfix 的认证提交端口 587 发出，以 `cnki.help` 校验 TLS 证书。邮件中继、DKIM、域名 DNS 与 Roundcube 由邮件服务器独立配置。
5. 将 `frontend/dist/` 的内容发布到 `/var/www/cnki.help/`。线上 Nginx 为首页使用 `home.html`。普通构建可把 `index.html` 复制为 `home.html`，或更新预渲染首页的资源引用。同步重建两个 gzip 文件，保留旧哈希资源。Nginx 和 Spring 的上传上限分别为请求 9 MB 和单文件 8 MB。

生产配置、迁移和回滚步骤见 [发布说明](docs/RELEASE.md)。

公开仓库中的凭据示例留空。实际运行时由服务器配置注入。

## 校园手绘版更新

全站采用暖米色纸张、墨蓝描边、书本插画和自适应布局。PPT 导出与页面预览使用同一份幻灯片数据，内容超出版面容量时提示拆页。验证说明见 docs/CAMPUS-NOTEBOOK-UI.md。

## 专业写作与支付版

外置支付配置、回调路由及历史版本说明见 [docs/PROFESSIONAL-WRITING.md](docs/PROFESSIONAL-WRITING.md)。当前价格与计费以本页及系统展示为准。

## 论文转 PPT 与演讲稿

演示中心支持 DOCX 论文提取、PptxGenJS 可编辑 PPTX、逐页备注和独立答辩演讲稿。保存演示后可通过项目列表重新打开。论文支持章节创建、重命名与排序，本机草稿在同一账号和浏览器中可恢复。章节建议、独立润色、演示和讲稿在后台生成，可离开页面再返回查看。文献中心支持知网和百度学术入口、题录导入预览及关联到写作项目。DOCX 模板与资料按实际可提取内容预览，原始资料保存到项目后可下载。
