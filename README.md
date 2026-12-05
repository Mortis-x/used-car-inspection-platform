# 二手车检测报告与车况可信存证平台

平台覆盖车辆建档、检测填报、审批出证、公开验真和纠纷处理。前端使用 Vue 3、Vite 和 Element Plus。后端使用 Java 21、Spring Boot、MyBatis-Plus 和 Flyway。MySQL 保存业务数据，Redis 提供车辆级锁，MinIO 保存检测附件。

## Windows 本地开发

双击 `start-dev.cmd` 即可启动本机开发实例，也可以在项目根目录执行 `.\start-dev.cmd`。脚本沿用前端 `5174`、后端 `8082` 和 `car_inspection_ydsj_v2` 数据库，成功后打开登录页。日志在 `.local`。后端源码修改后，可在旧后端停止时执行 `.\start-dev.cmd -BuildBackend` 重新打包并启动。

已有 Windows 版 MinIO 时，可在 `.local/minio-home.txt` 写入其目录绝对路径。脚本使用该目录中的 `minio.exe` 和 `data`，可以继续读取已有附件。没有此配置时，脚本尝试项目的 `tools/minio` 目录，接着尝试 Compose 服务。

准备 JDK 21、Maven、Node.js 和 npm。以下命令以项目根目录为起点。使用 Docker Compose 启动中间件，或连接已经运行的服务。

```powershell
docker compose --profile minio up -d
docker compose --profile minio ps
```

如果使用 Windows 版 MinIO，将 `minio.exe` 放入 `tools/minio`，执行 `docker compose up -d mysql redis`，再在单独的终端执行 `powershell -ExecutionPolicy Bypass -File tools/minio/start-minio.ps1`。

| 服务 | 默认地址或端口 |
| --- | --- |
| 前端 | `http://localhost:5173` |
| 后端 | `http://localhost:8081` |
| MySQL | `localhost:3307`，库名 `car_inspection` |
| Redis | `localhost:6380` |
| MinIO | `http://localhost:9000`，控制台 `http://localhost:9001` |

在一个 PowerShell 终端启动后端。Flyway 会在启动时执行数据库迁移，首次启动会初始化演示账号和车辆。

```powershell
Set-Location backend
mvn.cmd spring-boot:run
```

在另一个 PowerShell 终端安装前端依赖并启动。

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run dev
```

打开前端，以 `admin` / `123456` 登录。其他演示角色和操作流程见 [演示脚本](docs/演示脚本.md)。

后端支持通过 `DB_HOST`、`DB_PORT`、`DB_NAME`、`DB_USER`、`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PORT`、`MINIO_ENDPOINT`、`MINIO_ACCESS_KEY` 和 `MINIO_SECRET_KEY` 连接本机已有服务。改用其他后端端口时，在后端终端设置 `SERVER_PORT`，并在前端终端设置 `VITE_API_TARGET` 为对应的后端地址。改用其他前端地址时，同步设置后端的 `VERIFY_URL`，以便报告二维码指向该实例。

## 默认端口已被占用时

如果本机已有 MySQL、Redis 和 MinIO，可复用它们并为新实例指定单独的数据库、Redis 逻辑库和存储桶。以下命令从各自的 `backend` 和 `frontend` 目录运行。

```powershell
# 后端，先构建 jar 或复用已构建的 jar
mvn.cmd '-Dmaven.repo.local=../.local/maven-repo' package
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = '8082'
$env:DB_NAME = 'car_inspection_ydsj_v2'
$env:SPRING_DATA_REDIS_DATABASE = '1'
$env:MINIO_BUCKET = 'car-evidence-ydsj-v2'
$env:VERIFY_URL = 'http://127.0.0.1:5174/verify'
java -jar target/car-verify-backend-1.0.0.jar
```

```powershell
# 前端
$env:VITE_API_TARGET = 'http://127.0.0.1:8082'
npm.cmd run dev -- --host 127.0.0.1 --port 5174 --strictPort
```

## 批量业务与超时规则

- 车辆档案支持下载 JSON 模板并批量导入，每批最多 100 辆。导入为同一事务，校验失败会回滚整批。停用后保留档案与报告，车辆退出报告市场并停止接受新检测委托和新交易意向。
- 检测单列表可勾选待出报告的检测单并批量生成，每批最多 50 张。每张单单独校验和提交，页面列出失败原因。检测委托也可用 JSON 数组批量导入，每条填写 `vehicleId`、`templateId` 和 `inspectorId`，可选 `remark`；待检测委托可调整检测师和备注。
- 默认待检测单 168 小时未开始会自动撤回，交易意向 72 小时未响应会自动取消，并写入系统审计记录。复核超过 48 小时、未结纠纷超过 72 小时会在对应角色工作台提示。可通过 `APP_WORKFLOW_ORDER_START_HOURS`、`APP_WORKFLOW_INTENTION_RESPONSE_HOURS`、`APP_WORKFLOW_REVIEW_HOURS`、`APP_WORKFLOW_DISPUTE_HOURS` 调整时限。设置 `APP_WORKFLOW_EXPIRE_ENABLED=false` 可关闭自动撤回和取消。
- 新签发或审批更正的报告使用新版存证，覆盖车辆展示字段、检测项明细和附件指纹。已签发的历史报告沿用原快照的覆盖范围，可走更正审批签发新版。

## 构建与测试

- 后端目录执行 `mvn.cmd package`，运行单元测试并生成 `target/car-verify-backend-1.0.0.jar`。
- 前端目录执行 `npm.cmd run build`，生成 `dist/`。
