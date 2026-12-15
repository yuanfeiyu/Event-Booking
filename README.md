# 高校学生活动预约系统

管理员登录后台创建活动、发布海报、查看报名和签到名单。参与人无需注册，打开分享链接或扫码即可报名，到场后用报名手机号签到。

## 快速开始

在项目根目录（包含 `mvnw.cmd` 和 `compose.yml` 的目录）打开 PowerShell，选择一种启动方式。**要查看本机 MySQL80 中已有的活动，请选方式一。** Docker 版使用独立数据库，两边的活动和管理员账号各自保存。

### 方式一：使用本机 MySQL80

确认已安装 JDK 21 或更高版本，并启动 Windows 的 `MySQL80` 服务。首次在新电脑上运行，请先完成[本地数据库初始化](#本地数据库初始化)。已配置好数据库和管理员账号时，直接运行以下命令。

```powershell
.\mvnw.cmd spring-boot:run
```

保持终端打开，访问 [本机管理员登录页](http://localhost:8080/login)。默认账号为 `admin`，密码使用首次启动时设置的管理员密码。按 `Ctrl+C` 停止应用。

### 方式二：使用 Docker Compose

启动 Docker Desktop 或其他已安装 Docker Compose 的 Docker 环境。仅在项目根目录还没有 `.env` 时执行以下命令。

```powershell
Copy-Item .env.example .env
```

打开 `.env`，分别填写 `MYSQL_ROOT_PASSWORD` 和 `MYSQL_PASSWORD`，保存后启动。密码含 `$` 时用单引号包裹。

```powershell
docker compose up --build --wait
docker compose ps
```

启动成功后打开 [Docker 版管理员登录页](http://localhost:18080/login)。首次按示例配置启动时，演示账号和密码均为 `admin`。自定义初始密码需至少 10 个字符、至多 72 个 UTF-8 字节。以后使用首次创建的账号登录。

执行 `docker compose down` 停止服务，执行 `docker compose up --wait` 再次启动。MySQL 8.0 会复用 `mysql-data` 数据卷，请保留首次配置的数据库密码。启动失败时用 `docker compose logs app mysql` 查看日志。

## 发布第一场活动

系统按北京时间显示。请在报名截止前发布，时间安排须满足「报名截止 ≤ 活动开始 ＜ 活动结束」。

**想立即试完报名和签到？** 将报名截止时间设为 10 分钟后，开始时间设为 20 分钟后，结束时间设为 1 小时后。签到从活动开始前 30 分钟开放，到活动结束时关闭。

1. **创建活动**。登录后点击「创建活动」，填写名称、类型、简介、地点、人数上限和时间。直播链接和附件可选。点击「保存草稿」。
2. **发布海报**。在活动列表找到刚创建的活动，点击「发布海报」→「查看海报」。确认内容后回到列表，点击「复制海报链接」分享给参与人。
3. **报名**。点击海报上的「打开报名入口」或扫描报名二维码，填写姓名、手机号和学院，点击「提交报名」。页面应显示「报名成功」。
4. **签到**。管理员回到活动列表，点击活动名称 →「打开签到二维码」。参与人扫描这个签到码，输入报名时使用的手机号，点击「提交签到」。
5. **核对结果**。管理员刷新活动详情页，在「报名名单」中查看参与人、签到状态和首次签到时间。

### 用手机扫码

电脑和手机连接同一 Wi-Fi。在电脑上运行 `ipconfig`，找到当前 Wi-Fi 的 IPv4 地址。用这个地址替换下面的示例 IP，并确认手机浏览器能打开对应的登录页。

| 启动方式 | 在电脑浏览器中打开的地址 |
| --- | --- |
| 本机 MySQL80 | `http://192.168.1.20:8080/login` |
| Docker Compose | `http://192.168.1.20:18080/login` |

在后台「系统设置」核对公开访问地址。跟随模式下，用上面的局域网地址登录即可。若从 `localhost` 打开后台，可以直接填写电脑的 IPv4，例如 `192.168.1.20`，系统沿用浏览器的协议和端口。也可以填写完整地址。保存后，所有活动的海报分享链接、报名码和签到码都使用这个地址，后台仍可在本机操作。

首次初始化时，已配置的 `ACTIVITY_PUBLIC_BASE_URL` 会作为初始固定地址，留空则默认跟随。以后以数据库中保存的选择为准。换 Wi-Fi 后可在后台更新地址，或点击「恢复跟随访问地址」并用新局域网地址访问。无需修改 `.env`、重启或重新发布。重新打开活动页面，分享新链接和二维码，旧截图可能失效。若手机打不开页面，请检查电脑防火墙是否允许局域网访问对应端口。

## 本地数据库初始化

本机启动默认连接 `127.0.0.1:3306/campus_activities`。首次运行 Maven Wrapper 需要联网下载 Maven 和项目依赖。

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
