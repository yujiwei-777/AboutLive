# AboutLive · 校园图文社区

[在线体验](https://yujiwei-777.github.io/AboutLive/) · [构建与测试](https://github.com/yujiwei-777/AboutLive/actions) · [手机截图](docs/mobile.png)

移动互联网实践课程项目的重构版。学生可以发布配图随笔，按话题、正文或作者搜索动态，评论同学的作品，并在自己的收藏夹中回看。

![AboutLive 的图文广场](docs/home.png)

**体验路径**　打开演示，搜索「日落」，收藏林间的动态，然后在「我的收藏」里评论。刷新页面后记录仍在。演示使用浏览器本地存储，各访客的数据互相独立。账号注册、跨用户交流和天气查询请在本地运行。

## 工程设计

| 目录 | 技术 | 职责 |
| --- | --- | --- |
| `web` | uni-app、Vue 3、Vite | H5 端适配手机与桌面。压缩上传图片，按构建模式切换 HTTP 接口和本地演示数据 |
| `server` | Java 21、Spring Boot、Spring JDBC | 注册登录、动态、评论和收藏。H2 文件库开箱运行，可配置 MySQL |
| `campus` | Python、FastAPI | 独立的天气查询服务，第三方接口超时不阻塞社区请求 |

- **登录与权限**　以 BCrypt 保存密码哈希，服务端从会话读取身份。删除动态时同时匹配动态 ID 与作者 ID。
- **列表与搜索**　按动态 ID 倒序分页，每页 12 条。前端通过请求序号忽略较晚返回的旧搜索结果。
- **数据一致性**　收藏表以用户和动态组成联合主键，重复收藏不会新增记录。删除动态时通过外键级联清理评论与收藏。
- **图片处理**　浏览器先将长边缩至 1200 像素以内，再转成 JPEG。当前版本将小图随动态存储，适合课程演示，大规模部署可拆分到对象存储。

## 本地运行

准备 JDK 21、Maven 3.9 和 Node.js 22。在仓库根目录打开两个终端。

```sh
cd server
mvn spring-boot:run
```

```sh
cd web
npm ci
npm run dev -- --port 5187
```

访问 [本地首页](http://127.0.0.1:5187/)，注册昵称并设置至少 8 位密码。前端代理将 `/api` 请求转发至 `127.0.0.1:1226`。首次启动会创建 `server/data` 并插入三条示例动态，示例作者无法登录。

如需切换 MySQL，请新建独立的空库，设置 `DB_URL`、`DB_USER`、`DB_PASSWORD` 后启动服务。示例连接串为 `jdbc:mysql://localhost:3306/aboutlive_demo`。重构版使用新表结构，未提供旧数据迁移。自动化测试使用 H2 的 MySQL 兼容模式。

### 可选天气服务

进入 `campus`，在 Python 3.11 虚拟环境中执行 `pip install -r requirements.txt`，通过环境变量 `JUHE_WEATHER_KEY` 配置聚合数据天气接口，再运行 `uvicorn weather:app --port 8080`。未配置时社区功能仍可独立运行。

## 验证与发布

- `server` 下执行 `mvn verify`，用 MockMvc 和内存数据库验证注册、权限、搜索、分页、评论及收藏。
- `web` 下执行 `npm run build` 构建连接后端的 H5 版本，`npm run demo` 构建浏览器本地版。两者均输出到 `dist/build/h5`。
- 推送到 `main` 后，GitHub Actions 运行测试并构建两种版本，将演示版部署到 GitHub Pages。

本仓库聚焦图文社区与天气服务。课程原型中的校内账号绑定、课表、电费、私聊、管理后台与 AI 扩展未纳入当前版本。示例数据为虚构内容。
