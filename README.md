# 高校学生活动预约系统

管理员可以创建活动、保存草稿并发布海报。参与人可通过手机上的分享链接或报名二维码查看活动并提交报名。管理员可点开活动名称核对报名和签到名单，活动列表显示已报名人数和人数上限。活动按北京时间显示，活动与管理员账号保存在 MySQL。

## 本地启动

需要 JDK 21 或更高版本、MySQL 8.0，以及 Maven Wrapper 首次下载发行版和依赖所需的网络访问。为本项目创建一个使用 utf8mb4 字符集的空 MySQL 数据库和专用账号，授予其该数据库的读写和迁移权限。Flyway 会在启动时迁移数据库，并插入演示用的活动类型和学院选项。

在项目根目录用 PowerShell 设置连接信息，替换下列示例中的数据库账号和密码。

```powershell
$env:ACTIVITY_DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_activities'
$env:ACTIVITY_DB_USER = 'campus_activity'
$env:ACTIVITY_DB_PASSWORD = '<你的数据库密码>'
$env:ACTIVITY_ADMIN_PASSWORD = '<首次启动时设置的管理员密码>'
.\mvnw.cmd spring-boot:run
```

打开 [管理员登录页](http://localhost:8080/login)。默认管理员账号为 `admin`，也可在首次启动前通过 `ACTIVITY_ADMIN_USERNAME` 指定。首次启动时需提供至少 10 个字符、至多 72 个 UTF-8 字节的管理员密码，数据库保存密码摘要。后续启动使用已保存的账号，修改环境变量不会覆写密码。

管理员登录后创建活动。示例演示应选择一个未来的报名截止时间，且满足「报名截止 ≤ 活动开始 ＜ 活动结束」。保存草稿后点击「发布海报」，再点击「查看海报」。

## 局域网二维码演示

让电脑和手机连接同一局域网。把 Web 应用地址设置为手机可直接访问的电脑 IP 和端口，例如在启动前设置 `ACTIVITY_PUBLIC_BASE_URL=http://192.168.1.20:8080`，并用该地址打开管理页和海报。把示例 IP 换成电脑的局域网地址，确保系统允许该端口的局域网访问。若未设置该变量，二维码使用浏览器访问海报时的协议、主机和端口，因此通过 `localhost` 打开海报会生成只能访问本机的二维码。

已报名的参与人使用报名时的手机号签到。管理员在活动详情页点击「打开签到二维码」，现场展示该场活动的独立签到码。签到窗口从活动开始前 30 分钟起，到活动结束时截止。管理员可在报名名单查看签到状态和首次签到时间。

## Web 集成测试

使用与开发数据库独立的 MySQL 测试库，提供可在该测试库执行 Flyway 迁移的账号。测试从登录、后台表单、发布和公开页面发起请求，并解码实际生成的二维码。

```powershell
$env:ACTIVITY_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/campus_activities_test'
$env:ACTIVITY_TEST_DB_USER = 'campus_test'
$env:ACTIVITY_TEST_DB_PASSWORD = '<你的测试库密码>'
.\mvnw.cmd test
```

未配置测试库 URL 时，Maven 会跳过这组需要真实 MySQL 的集成测试。
