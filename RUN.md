# 二手车检测报告与车况可信存证平台｜答辩操作手册
## 首次运行
Windows 11；使用可写的短路径（如 D:\car），解压 ZIP，不能在压缩包内直接运行。先执行 java -version、mysqld --version、mysqladmin --version，确认 PATH 中有 JDK 21、MySQL Server 8.0 的 bin。测试使用 PowerShell 7；脚本若被学校策略拦截，请联系机房管理员。不要把数据库配置或密码发给他人。
1. 演示包已有 platform.jar。源码包须先在根目录运行 .\build.ps1（Node.js 22+、npm、Maven 3.9、JDK 21，首次需联网下载依赖）。离线且已有缓存与 node_modules 时才用 -Offline。
2. 双击 demo.cmd，或运行 pwsh -NoProfile -File .\demo.ps1 -DbPort 13388。仅监听本地 18081 和 13388。脚本用独立数据目录与随机口令，不复用现有库。首次初始化可能较慢，Started 提示后稍等演示数据写入，再进入 http://127.0.0.1:18081/login 。登录 inspector / 123456。若出现端口占用请先退出上次会话，不要结束系统数据库。请等待终端中的启动日志，而不是只看窗口是否打开。
3. 推荐在同一目录另开终端执行 node tools/flow.mjs （Node 22+，每个全新会话只运行一次，真实写入第一辆车的检测记录）。结尾 PASS 后复制 RP 编号。用 inspector 查看检测单、报告与 PDF；在 http://127.0.0.1:18081/verify 粘贴编号，核对 88 分、A、序号 1、脱敏车牌。报告编号每次重新生成，不要照抄报告截图。用浏览器设备模式检查 390×844 页面；回环地址不能直接给另一台手机扫码。
4. 不装 Node 也可手工演示：dealer 委托检测 → inspector 接单，逐项填写分数和缺陷、提交、申请出报告 → operator 通过复核 → 复制新编号验真。三个演示账号口令均为 123456，只能用于隔离教学环境。
5. 在原终端按 Ctrl+C 停止并等待 MySQL 退出。每次重新启动均创建新会话，旧数据目录保留在 .local，不自动续用；需要的 PDF 请提前导出。脚本不会安装服务。临时库在初始化阶段不监听公网，初始口令由启动 SQL 随机设置。不要把 .local 提交或对外共享。
## 扩展测试与完整部署
源码版从根目录执行 node tools/check.mjs；生成样本之后可执行 node tools/pdf.mjs 与 node tools/load.mjs（会增加验真日志）。浏览器测试需 Edge、Playwright（可 npm install --no-save --package-lock=false playwright），执行 node tools/pages.cjs。截图在 .local。
单机脚本不启动 Redis 或 MinIO，使用项目的单机锁回退，不含附件上传。完整演示另用空环境，在源码根执行 docker compose --profile minio up -d，检查 3307/6380/9000，设置 VERIFY_URL=http://127.0.0.1:8081/verify、SERVER_ADDRESS=127.0.0.1 后用 java -jar platform.jar；勿同时用单机脚本。Compose 部署未在本次验证。仅限隔离环境，正式部署必须替换演示口令、密钥和端口暴露配置。
## 版本
本地副本基于 a4acc70（11 条原历史），8955bb9 是 17 个原工作区文件的快照，后续 Codex 提交是本次补充工作，不是组员既往记录。原项目和报告模板均未修改。以本说明为准，原 README 的 start-dev.cmd 不在仓库。
