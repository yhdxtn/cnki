# cnki.help 学术写作与演示平台

[cnki.help](https://cnki.help/) 提供邮箱验证码注册、登录、项目管理和章节草稿生成。用户使用自己的邮箱注册网站账号，验证码从 `noreply@cnki.help` 发出。专业开题报告工作台通过服务端调用 `gpt-6-luna`，支持每篇 ¥9.90 直接支付、积分充值、10 积分 AI 修改、云端保存、历史版本和 Word 导出。

## 项目结构

| 路径 | 内容 |
| --- | --- |
| `frontend/` | Vue 3、TypeScript 和 Element Plus 前端 |
| `backend/` | Java 21、Spring Boot、JPA 和 Flyway，提供项目与写作接口 |
| `accounts/` | PHP 注册、登录、会话、管理员鉴权和验证码邮件，以及网站账号表结构 |
| `deploy/` | 线上 Nginx、PHP-FPM 和 systemd 配置参考，含外置配置示例 |
| `docker-compose.yml` | 原项目的本地开发 MySQL 服务 |

管理后台位于 `/admin`。写作接口与项目接口由 Nginx 校验会话后转发，Java 服务监听回环地址。首页最近报告使用真实数据，部分旧管理页面仍含演示数据，PPT 工作台支持页面编辑、排序和 PptxGenJS 4.0.1 导出，文字可在 PowerPoint 中继续编辑。文献模块部分功能仍为界面原型，开题报告工作台支持原生 DOCX 导出。

## 构建

后端使用 JDK 21 和 Maven。在 `backend/` 执行：

```sh
mvn package
```

前端在 `frontend/` 构建。生产站点使用同域 `/api`：

```sh
npm install
VITE_API_BASE_URL=/api npm run build
```

PowerShell 中先执行 `$env:VITE_API_BASE_URL='/api'`，再执行 `npm run build`。线上这一版使用 Node.js 24、Vite 7 构建。

## 运行配置

1. 在 MySQL 准备 `cnki_academic` 库。Spring Boot 在启动时执行项目表的 Flyway 迁移。网站账号和验证码表使用 `accounts/schema.sql`。PHP 数据库用户 `cnki_accounts@localhost` 需要网站账号表的 SELECT、INSERT 权限，以及验证码表的 SELECT、INSERT、UPDATE、DELETE 权限。
2. 按 `backend/.env.example` 设置 `/etc/cnki-academic.env`。systemd 单元读取其中的数据库凭据和模型配置，并运行 `/opt/cnki-academic/app.jar`。
3. 将 `accounts/` 的三个 PHP 文件放到 `/opt/cnki-academic/`。按 `deploy/examples/` 创建 `/etc/cnki-accounts/config.php` 和 `verification.php`，填入本机对应的值。账号服务使用 `cnkiweb` 用户和 `/var/lib/cnki-accounts` 会话目录。
4. 验证码通过本机 Postfix 的认证提交端口 587 发出，以 `cnki.help` 校验 TLS 证书。邮件中继、DKIM、域名 DNS 与 Roundcube 由邮件服务器独立配置。
5. 将 `frontend/dist/` 的内容发布到 `/var/www/cnki.help/`。线上 Nginx 为首页使用 `home.html`；普通构建可将 `index.html` 一并复制为 `home.html`。部署配置中的证书路径、网页邮箱 FastCGI 套接字及 Nginx snippet 应与目标主机匹配。

公开仓库中的凭据示例留空。实际运行时由服务器配置注入。

## 校园手绘版更新

全站采用暖米色纸张、墨蓝描边、书本插画和自适应布局。PPT 导出与页面预览使用同一份幻灯片数据，内容超出版面容量时提示拆页。验证说明见 docs/CAMPUS-NOTEBOOK-UI.md。

## 专业写作与支付版

完整说明见 [docs/PROFESSIONAL-WRITING.md](docs/PROFESSIONAL-WRITING.md)，包括计费规则、外置支付配置、回调路由、升级步骤和验证边界。项目包中的 `release/` 提供编译成品。

## 论文转 PPT 与演讲稿

演示中心支持 DOC/DOCX 论文提取、本地模板模式、AI PPT 快速/标准/深度生成、独立答辩演讲稿、逐页备注和可编辑 PPTX。文献中心支持用户隔离的文献管理。Word 模板可以提取部分格式信息。开题报告仍按 ¥9.90 直接支付，修改一次 10 积分。合入说明与验证边界见 [docs/PPT-SPEECH-MERGE.md](docs/PPT-SPEECH-MERGE.md)。
