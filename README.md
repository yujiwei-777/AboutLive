# AboutLive · 校园图文社区与生活服务

[在线体验](https://yujiwei-777.github.io/AboutLive/) · [手机预览](docs/mobile.png) · [本地运行](docs/setup.md) · [构建与测试](https://github.com/yujiwei-777/AboutLive/actions/workflows/pages.yml)

AboutLive 是一个面向大学生的移动 Web 应用，源自《移动互联网实践》课程项目。学生可以在广场发布校园随拍、按话题找帖子、和同学私聊，也可以查询课表和宿舍余电，或用本地大模型起草动态。

**技术栈**　uni-app · Vue 3 · Vite · Java 21 · Spring Boot 3.5 · Spring JDBC · H2 / MySQL · Python 3.11 · FastAPI · Ollama

![AboutLive 桌面端，展示校园工具栏、话题搜索和图文广场](docs/home.png)

**试一试**　搜索「日落」，收藏一条动态，再从「我的收藏」进入评论区。也可以打开「管理」隐藏这条动态，观察广场和收藏夹的变化，再将它恢复。

GitHub Pages 提供免登录演示，操作只影响当前浏览器。课表、电量、私聊和 AI 文案使用示例数据。真实账号与跨用户私聊可在本地运行，校内查询和模型推理需要额外配置。

## 系统架构

```mermaid
flowchart LR
    UI[uni-app / Vue 3] -->|/api| Java[Spring Boot]
    Java -->|Spring JDBC| DB[(H2 或 MySQL)]
    UI -->|/campus| Py[FastAPI]
    Py --> Bot[课表与电费插件]
    Py --> Weather[天气服务]
    Py --> AI[本机 Ollama]
    UI -. Pages 演示 .-> Local[浏览器本地存储]
```

| 模块 | 主要职责 | 关键实现 |
| --- | --- | --- |
| [H5 前端](web/src) | 移动端与桌面端布局、图文发布、搜索、私聊 | Vue Composition API、Canvas 图片压缩、Vite 构建模式 |
| [社区后端](server/src/main/java/com/aboutlive) | 注册登录、动态、评论、收藏、私聊、内容审核 | Spring MVC、HttpSession、BCrypt、JdbcClient |
| [数据层](server/src/main/resources/schema.sql) | 用户关系、消息状态、内容可见性 | 联合主键、外键级联、会话查询索引 |
| [校园服务](campus/bridge.py) | 课表截图、主电表与空调分表查询、AI 文案生成 | FastAPI、Pydantic、Selenium 插件、Ollama Chat API |

社区和校园工具可以分别启动。首次运行社区时，Spring Boot 会初始化 H2 文件库并写入示例动态，无需配置校内网络或本地模型。

## 关键设计

### 私聊如何避免把新消息误标为已读？

打开会话后，前端每 3.5 秒携带最后一条消息的 ID 拉取增量，每批最多 100 条。收到整批数据时立即继续拉取。服务端根据登录用户与对方 ID 限定会话范围，更新已读状态时再加上 `id <= last`。即使在拉取和确认之间又收到消息，新消息也会保留未读状态。

[消息接口](server/src/main/java/com/aboutlive/Messages.java) · [前端会话逻辑](web/src/Campus.vue)

### 连续搜索和翻页时，如何保持列表稳定？

动态按 ID 倒序排列，下一页从上一页末尾的 ID 向前查询，每次返回最多 12 条。用户连续修改关键词时，前端只采用最新一次请求的结果，避免较慢的旧响应覆盖当前列表。

[动态查询](server/src/main/java/com/aboutlive/Community.java) · [搜索与分页](web/src/pages/index/index.vue)

### 收藏、删除和审核如何协同？

收藏表以 `(member_id, post_id)` 为联合主键，重复点击收藏只保留一条记录。作者删除动态后，数据库级联清理评论和收藏。管理员隐藏动态时则单独记录可见性，恢复后原有互动仍在。服务端在每次审核操作前检查管理员权限。

[数据库表结构](server/src/main/resources/schema.sql) · [审核接口](server/src/main/java/com/aboutlive/Moderation.java)

### 图片上传如何控制体积？

浏览器通过 Canvas 将图片长边限制在 1200 像素以内，编码为 JPEG 后再提交。服务端限制编码后的长度。目前小图与正文一同存储，便于本地复现。图片数量增加后，可改用对象存储和独立缩略图，减少列表请求携带的数据量。

[图片处理代码](web/src/api.js)

## 测试与发布

| 测试 | 覆盖场景 |
| --- | --- |
| [5 个 Java 集成测试](server/src/test/java/com/aboutlive/CommunityTest.java) | 使用 JUnit 5、MockMvc 和 H2 验证私聊隔离、未读计数、审核权限、分页、收藏去重及输入校验 |
| [3 个 Python 单元测试](campus/test_bridge.py) | 使用 unittest 和模拟响应验证课表图片返回、双电表映射与 Ollama 响应解析 |

[GitHub Actions](.github/workflows/pages.yml) 在 `main` 分支推送后执行测试，分别构建连接后端的 H5 版本和本地演示版，再将演示版发布到 GitHub Pages。数据库测试使用 H2 的 MySQL 兼容模式。校内系统与真实模型需在本地单独联调。

## 快速启动

准备 JDK 21、Maven 3.9 和 Node.js 22，在仓库根目录打开两个终端。

```sh
# 终端 1
cd server
mvn spring-boot:run
```

```sh
# 终端 2
cd web
npm ci
npm run dev -- --port 5187
```

打开 [本地首页](http://127.0.0.1:5187/)。用两个独立的浏览器会话分别注册账号，即可验证私聊和未读计数。MySQL 配置、管理员授权、校内插件和本地模型的接入步骤见[运行指南](docs/setup.md)。
