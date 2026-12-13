# AboutLive 运行指南

[返回项目首页](../README.md) · [在线体验](https://yujiwei-777.github.io/AboutLive/)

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

### 校园工具

在 `campus` 下启用 Python 3.11 虚拟环境。完整的校内查询需另备受信任的课程 Bot 目录，包含 `src/plugins/kebiao.py` 和 `src/plugins/elebot.py`。校内插件、登录数据和截图没有上传到仓库。PowerShell 启动示例如下。

```powershell
python -m pip install -r plugins.txt
$env:ABOUTLIVE_BOT_DIR = 'D:\path\to\bot'
python -m uvicorn weather:app --host 127.0.0.1 --port 8080 --no-access-log
```

- 课表可以直接导入截图，或通过原插件和 Edge 查询。学号和密码仅用于本次查询，不写入绑定文件。返回图片后清理临时目录。
- 电费提供主电表和空调分表查询。默认宿舍按社区账号保存在本机浏览器，可解除绑定。旧插件使用 HTTP 连接学校电费系统，请仅在可信校内网络使用。
- AI 文案调用本机 Ollama 的 `/api/chat`，模型默认 `qwen2:7b`，可通过 `OLLAMA_DEFAULT_MODEL` 选择已安装的模型。生成结果可以填入动态草稿。
- 校园服务仅供单机使用，不应将端口或开发代理暴露到公网。天气和 AI 无需原插件，安装基础依赖即可。

只使用天气和 AI 时，将上面的 `plugins.txt` 换成 `requirements.txt`，跳过 Bot 目录设置。天气查询需要在启动前设置环境变量 `JUHE_WEATHER_KEY`。社区服务可以独立运行。

### 私聊与管理

用两个浏览器分别注册账号，在私聊中选择对方。会话每 3.5 秒拉取增量消息，已读标记只更新至最后一条已收到的消息。服务端使用登录身份限定会话范围。

管理员由数据库维护。确认目标是自己已注册的账号后，替换下面的昵称并在对应数据库执行授权，刷新页面即可进入管理面板。使用 H2 文件库时应先停止 Java 服务再用数据库客户端操作。

```sql
INSERT INTO community_admins(member_id)
SELECT id FROM members WHERE nickname='你的昵称' AND password_hash IS NOT NULL;
```

管理员可以查看注册人数、隐藏和恢复动态、删除公开评论。管理接口不提供私聊记录。Pages 版的操作只影响当前浏览器，课表、电量、聊天对象、AI 文案和管理权限均为本地示例。

## 验证与发布

- `server` 下执行 `mvn verify`，用 MockMvc 和内存数据库验证注册、权限、搜索、分页、评论及收藏。
- `web` 下执行 `npm run build` 构建连接后端的 H5 版本，`npm run demo` 构建浏览器本地版。两者均输出到 `dist/build/h5`。
- `campus` 下执行 `python -m unittest test_bridge`，用模拟响应检查课表、双电表和 Ollama 适配逻辑。
- 推送到 `main` 后，GitHub Actions 运行测试并构建两种版本，将演示版部署到 GitHub Pages。
