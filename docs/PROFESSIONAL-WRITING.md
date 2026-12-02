# 专业开题报告与支付版 · 2026-11-28

本页记录 2026-11-28 的历史版本。当前计费、任务流程和部署步骤见 [README](../README.md) 与 [发布说明](RELEASE.md)。

本项目包含完整源码、前端构建成品和 Java 21 后端 JAR。本版于 2026-11-28 部署到 cnki.help；已备份旧程序、数据库和站点配置，尚未执行真实资金支付。

## 本版规则

- 开题报告每篇 ¥19.90，直接使用已开通的支付方式，无需先充值。历史待支付订单保留创建时的金额。目前支付宝收银台验证通过；微信商户通道尚未配置，入口暂时隐藏。
- 购买权益绑定用户与报告，含一次完整草稿生成。题目和研究要求在创建时确定，购买后不可换题复用权益。
- 已购买报告的 AI 修改每次 10 积分；手动编辑、保存、下载免费。
- 积分充值 ¥1 = 10 积分，最低 ¥10；本版支持 10–1000 元整元充值。
- 付款前服务端固定金额，浏览器无法自行设价。订单分别记录报告购买和积分充值。
- 服务端验签回调后入账；订单号、金额、支付类型和商户身份必须匹配。重复通知不重复发放权益。
- 修改时扣款与版本写入位于同一数据库事务，模型失败时回滚积分；并发修改采用行锁及版本号，防止透支和覆盖新稿。
- 不赠送购买积分。人工补偿积分提供管理员专用接口，常规积分来源为充值。

## 写作能力

专业工作台包含研究题目、学科、学位、目标字数、研究问题、学校要求和参考资料。正文按背景意义、文献综述、研究问题、方法、技术路线、创新点、进度和参考文献组织。缺乏依据的内容标记待补充，不承诺查重率或生成数据真实性。

报告正文、历史版本和订单保存在 MySQL。正文手动编辑后点击“保存修改”；离开未保存页面时会提醒。AI 修改前须保存手动编辑。首页展示真实的最近开题报告。其他旧模块中仍有演示内容，本版没有把所有管理统计和文献模块改造为业务数据。

支持可编辑 `.docx`、UTF-8 `.txt` 和浏览器打印/PDF。DOCX 使用原生 Open XML 段落、标题样式、A4 纸张；正文中的表格仍按纯文本保存。原 PPTX 编辑/导出继续保留。

## 包内结构

- `frontend/`：Vue / TypeScript 源码与依赖锁定文件。
- `backend/`：Spring Boot 源码、Flyway V3 迁移、11 项交易测试。
- `accounts/`：原邮箱验证码、登录和会话服务。
- `deploy/`：Nginx、systemd、PHP-FPM 和外置配置示例。
- `release/web/`：已构建网站，包含 index.html 和 home.html。
- `release/app.jar`：已构建后端，不含生产配置。
- `docs/PROFESSIONAL-WRITING.md`：本说明。
- `docs/verification/`：测试报告及界面检查截图（使用测试数据）。

## 支付配置

已按商户网关官方文档 https://pay.1kexiu.xyz/docs/api 对接 `submit.php` 页面支付、`api.php` 服务端查单、MD5 回调验签；签名测试使用该文档公开的测试向量。软件监控密钥不用于网站支付，代码无需配置它。

在服务器已有 `/etc/cnki-academic.env` 中补充：

```ini
PAYMENT_ENABLED=true
PAYMENT_CHANNELS=alipay
PAYMENT_BASE_URL=https://pay.1kexiu.xyz
PAYMENT_PID=填写商户PID
PAYMENT_KEY=填写支付对接KEY
PAYMENT_SITE_URL=https://cnki.help
```

不要将支付 KEY、模型 KEY、数据库密码写入前端或公开源码。压缩包不含这些生产凭据。已用提供的 PID/KEY 完成只读商户查询，返回 code=1、active=1；这不代表已完成真实付款验收。

异步通知地址：`https://cnki.help/api/payments/notify`。返回地址为 `/workspace?order=订单号`，仅显示服务端订单状态；用户点击查询可从网关补查到账结果。回调在 Nginx 使用精确匹配路由，无登录要求，接口本身强制验签。其他 `/api/` 仍由 PHP 会话鉴权，Java 仅监听回环地址，不可直接暴露公网或信任客户端自行发送的 X-Cnki-Owner。

支付方式由 PAYMENT_CHANNELS 控制，默认 alipay。仅在商户后台配置好微信收款通道并验证成功后，才改成 alipay,wxpay。禁用的通道在前端不显示，后端拒绝创建对应订单。

本版未实现在线自动退款。退款和资金对账需要商户后台处理，并同步网站的对应权益与积分；不要仅在支付后台退款而保留网站已购买权益。

## 现有服务器升级步骤

1. 对 `cnki_academic` 数据库、`/var/www/cnki.help`、`/opt/cnki-academic/app.jar`、`/etc/nginx/conf.d/cnki.help.conf` 与 `/etc/cnki-academic.env` 做备份。
2. 在外置环境文件中确认数据库、模型和上面的支付配置；保留原 SMTP 和账号配置。服务账户必须具有 Flyway 建表权限。
3. 将 `release/app.jar` 复制到 `/opt/cnki-academic/app.jar`；执行 `systemctl restart cnki-academic`。应用启动自动执行 V3 迁移，创建报告、订单、钱包、流水和版本五张表，不改动账号及旧项目表。
4. 检查 `journalctl -u cnki-academic -n 80 --no-pager` 和 `curl http://127.0.0.1:18194/api/health`，确认迁移及启动成功后再更新前端。
5. 将 `release/web/` 文件复制到 `/var/www/cnki.help/`，保留旧哈希资源供已打开页面继续使用。新发布的 index.html 和 home.html 必须使用同一版本；移除旧的 index.html.gz/home.html.gz，或重新生成它们，防止 Nginx 的 gzip_static 返回旧首页。
6. 将 `deploy/cnki.help.conf` 中新增的精确 `/api/payments/notify` location 合并进线上配置，保留现有其他站点及邮件设置。执行 `nginx -t` 后再 `systemctl reload nginx`。
7. 登录测试账号，输入论文标题和可选 Word 模板，创建报告，支付 ¥19.90，确认订单变为 PAID 且只能解锁该账号的该篇报告；生成并刷新确认保留。
8. 充值 ¥10，确认只到账 100 积分；连续重复通知不重复加分；AI 修改成功扣 10 积分；用户取消付款应保持待支付。
9. 保存报告，导出 Word；重新登录确认历史版本仍存在；验证匿名用户无法调用写作/钱包接口。

失败时先恢复旧 JAR 和前端，停用新支付入口。已产生真实订单后不要直接删除新表或回滚交易数据；保留订单、流水和报告，以便对账和恢复。

## 从源码构建

JDK 21、Maven 3.9+；Node.js 22.12+（本次使用 24.19.0）。

```sh
cd backend
mvn clean package
cd ../frontend
npm ci
VITE_API_BASE_URL=/api npm run build
```

PowerShell 设置环境变量时使用 `$env:VITE_API_BASE_URL='/api'`。生产部署须复制 frontend/dist/index.html 为 home.html，或生成与本次构建匹配的预渲染首页。依赖版本与本次实际构建保持一致，锁定文件来自 npm 官方源。

## 已验证与边界

- Java 构建通过；11 项自动化测试通过，覆盖支付/金额/归属校验、回调验签、幂等、失败回滚、历史版本、免费手动保存及并发修改。事务测试使用 H2 MySQL 兼容模式；线上 MySQL 8.0 已成功执行 V3 迁移。
- Vue TypeScript 检查与生产构建通过。
- Chrome 在 1440px 与 390px 下检查，无横向溢出。使用隔离测试接口验证新建、支付表单金额、生成、保存、扣分、历史记录和充值换算，未进行资金支付。
- Chrome 实际下载 DOCX，检查包内 XML 与中文正文、样式；未使用 Microsoft Word/LibreOffice 做实际分页渲染验收。
- 商户只读查询通过，已在生产网关创建未付款测试订单，支付宝返回可用收银台；微信返回“当前商户无通道可用，请去配置”，因此线上仅启用支付宝。已验证匿名访问拒绝、管理员登录、未购买禁止生成、伪造回调拒绝、最低充值金额与充值换算。未执行真实支付或退款。
- 模型生成调用超时 110 秒。报告生成过程中事务持有报告行锁；小规模使用适用，高并发部署建议改为持久化异步任务与积分预占机制。
- 历史版本及订单列表当前各显示最近 30 / 50 条，报告列表显示最近 100 篇；数据仍保存在库中。
