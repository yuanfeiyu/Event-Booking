# 高校学生活动预约系统

管理员可以创建活动、保存草稿并发布海报。参与人可通过手机上的分享链接或报名二维码查看活动并提交报名。管理员可点开活动名称核对报名和签到名单，活动列表显示已报名人数和人数上限。活动按北京时间显示，活动与管理员账号保存在 MySQL。

## 用 Docker Compose 启动

在安装了 Docker 和 Docker Compose 的电脑上，进入项目根目录。首次使用时复制配置示例，并在 `.env` 里填写 `MYSQL_ROOT_PASSWORD` 和 `MYSQL_PASSWORD`。包含美元符号的密码请在 `.env` 中用单引号包裹。默认管理员账号和密码均为 `admin`，适用于本机及同一局域网内的演示。

```powershell
Copy-Item .env.example .env
```

填写后执行构建和启动。

```powershell
docker compose up --build --wait
docker compose ps
```

打开 [Docker 版管理员登录页](http://localhost:18080/login)。项目把应用构建为 `campus-activities:local`，Compose 启动独立的 MySQL 8.0 并等待数据库和应用就绪。首次启动时 Flyway 自动创建业务表，应用创建管理员。MySQL 使用内部网络及命名卷 `mysql-data` 保存账号、活动、报名、签到和附件。

修改 `.env` 中的 `ACTIVITY_HOST_PORT` 可以更换宿主机 Web 端口。手机扫码时，在同一 Wi-Fi 下将 `ACTIVITY_PUBLIC_BASE_URL` 设为电脑可达的局域网地址及实际映射端口，例如 `http://192.168.1.20:18080`。修改后重新执行 `docker compose up --wait` 应用配置。电脑切换 Wi-Fi 或重新连接后，请确认局域网 IP，更新公开地址并重新打开海报和签到二维码。

```powershell
docker compose logs app mysql
docker compose down
docker compose up --wait
```

`down` 后重新启动会复用数据卷。管理员自定义初始密码需满足原有长度规则，首次启动成功后管理员凭据从数据库读取。复用同一数据卷时，保留首次初始化使用的 MySQL 账号密码。

## 本地启动

需要 JDK 21 或更高版本、已启动的 Windows `MySQL80` 服务，以及 Maven Wrapper 首次下载发行版和依赖所需的网络访问。开发库 `campus_activities` 和集成测试库 `campus_activities_test` 都使用 `127.0.0.1:3306`，各自使用独立账号。直接连接已有的 `MySQL80` 服务即可。

### 首次初始化开发库

用有建库和授权权限的账号连接 `MySQL80`，为开发库创建账号。把示例密码换成自己的密码。若库和账号已经建好，直接使用现有账号和密码。

```sql
CREATE DATABASE IF NOT EXISTS campus_activities CHARACTER SET utf8mb4;
CREATE USER 'campus_activity'@'localhost' IDENTIFIED BY '<开发库密码>';
GRANT ALL PRIVILEGES ON `campus\_activities`.* TO 'campus_activity'@'localhost';
```

在项目根目录新建 `config/application.properties`，写入本机开发库密码。这个文件由 Spring Boot 在启动时读取，已加入 `.gitignore`。地址和账号默认来自 `src/main/resources/application.properties`。有需要时可通过 `ACTIVITY_DB_URL`、`ACTIVITY_DB_USER` 和 `ACTIVITY_DB_PASSWORD` 覆盖连接配置。

```properties
activity.db.password=<开发库密码>
```

在项目根目录用 PowerShell 启动。Flyway 会迁移开发库，并写入活动类型和学院选项。

```powershell
$env:ACTIVITY_ADMIN_PASSWORD = '<首次启动时设置的管理员密码>'
.\mvnw.cmd spring-boot:run
```

打开 [管理员登录页](http://localhost:8080/login)。默认管理员账号为 `admin`，也可在首次启动前通过 `ACTIVITY_ADMIN_USERNAME` 指定。首次启动时需提供至少 10 个字符、至多 72 个 UTF-8 字节的管理员密码，数据库保存密码摘要。后续启动使用已保存的账号，修改环境变量不会覆写密码。

管理员登录后创建活动。示例演示应选择一个未来的报名截止时间，且满足「报名截止 ≤ 活动开始 ＜ 活动结束」。保存草稿后点击「发布海报」，再点击「查看海报」。

## 局域网二维码演示

让电脑和手机连接同一局域网。把 Web 应用地址设置为手机可直接访问的电脑 IP 和端口，例如在启动前设置 `ACTIVITY_PUBLIC_BASE_URL=http://192.168.1.20:8080`，并用该地址打开管理页和海报。把示例 IP 换成电脑的局域网地址，确保系统允许该端口的局域网访问。若未设置该变量，二维码使用浏览器访问海报时的协议、主机和端口，因此通过 `localhost` 打开海报会生成只能访问本机的二维码。

已报名的参与人使用报名时的手机号签到。管理员在活动详情页点击「打开签到二维码」，现场展示该场活动的独立签到码。签到窗口从活动开始前 30 分钟起，到活动结束时截止。管理员可在报名名单查看签到状态和首次签到时间。

## Web 集成测试

在同一个 `MySQL80` 服务中初始化测试库。测试会写入活动、报名和签到数据，测试账号只授权访问这个独立的库。

```sql
CREATE DATABASE IF NOT EXISTS campus_activities_test CHARACTER SET utf8mb4;
CREATE USER 'campus_test'@'localhost' IDENTIFIED BY '<测试库密码>';
GRANT ALL PRIVILEGES ON `campus\_activities\_test`.* TO 'campus_test'@'localhost';
```

测试从登录、后台表单、发布和公开页面发起请求，并解码实际生成的二维码。测试库密码可保存在 `config/application.properties` 的 `activity.test-db.password`，也可通过 `ACTIVITY_TEST_DB_PASSWORD` 提供。

```powershell
$env:ACTIVITY_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_activities_test'
$env:ACTIVITY_TEST_DB_USER = 'campus_test'
.\mvnw.cmd test
```

未配置测试库 URL 时，Maven 会跳过这组需要真实 MySQL 的集成测试。
