# ICH · 非遗图鉴与互动体验

三人协作的 Android 课程项目。以 **非遗图鉴、互动体验、我的** 为三个入口，让用户了解非遗、动手体验并保存作品。

## 从这里开始

1. 阅读 [项目方案](项目.md)，确认首版范围。
2. 阅读 [三人分工](docs/分工.md)，了解 A / B / C 的修改边界。
3. 按 [影间非遗运行指南](docs/影间非遗运行指南.md) 初始化数据库、启动服务和运行 Android 应用。
4. 查看 [功能清单](docs/功能清单.md) 和 [统一接口文档](docs/接口文档.md)，了解完成状态和联调方式。
5. 按 [协作流程](CONTRIBUTING.md) 开分支、提 PR、合并交接。

## 集成检查与打包

在仓库根目录运行以下 PowerShell 命令。接口声明检查不需要启动后端。首次离线启动也能浏览内置的 59 项图鉴并进入体验。注册、登录、更新图鉴和云端同步需要服务。见[前端验收与运行说明](docs/前端验收-2026-12-23.md)。

```powershell
py -3 scripts/check-api.py
Set-Location android
.\gradlew.bat :app:assembleDebug :app:assembleWaterfallPreview :app:assembleRelease
.\gradlew.bat :app:testDebugUnitTest :app:testWaterfallPreviewUnitTest :app:testReleaseUnitTest
.\gradlew.bat :app:lintDebug :app:lintWaterfallPreview :app:lintRelease
```

APK 在 `android/app/build/outputs/apk/`。Debug 和 Release 共用包名，Release 默认未签名。独立版可以与主应用并存。详见 [25 项接口文档](docs/接口文档.md)。

## 水帘洞手势戏台测试

测试手机可安装独立预览包，无需登录。参见[真机测试流程与排错](docs/水帘洞真机测试.md)和[构建及素材说明](docs/水帘洞手势戏台.md)。

## 当前状态

- Android 客户端提供账号注册和登录、非遗图鉴和个人作品管理。「体验」首页以水帘洞为主图，可直达 3D 展馆、皮影创作、剪纸、扎染和木活字印刷，保留手作工坊总览和灯影戏台。也可从 [8 个图鉴条目](docs/接口文档.md#图鉴关联体验) 进入对应项目，退出后回到原详情。
- 后端使用 Spring Boot 和 MySQL，提供 59 条非遗目录、搜索分页、账号收藏、修改密码（旧 JWT 失效）、个人偏好设置、6 题非遗兴趣画像存储（`ich-interest-v1`）以及工坊作品 PNG 云同步。7–59 号附[官方来源](docs/非遗数据来源.md)，7–56 号使用服务端实拍封面，57、58 号使用内置工坊图片，59 号使用展馆模型渲染图。
- 要在完整版图鉴中看到新增的扎染、木活字和北京雕漆条目，请先在服务端重跑 [初始化脚本](database/init.sql)，再让客户端联网刷新图鉴。已有账号、收藏和作品数据会保留。
- 当前可调用接口见 [OpenAPI 快照](docs/openapi.json)，开发和联调使用 [统一 OpenAPI](docs/openapi-contract.json)。`contracts/` 保留团队早期接口草案和示例数据。

## 仓库结构

| 目录 | 内容 |
| --- | --- |
| `android/` | Android 工程；在 Android Studio 打开此目录 |
| `server/` | Spring Boot 后端 |
| `database/` | MySQL 建表和种子数据 |
| `scripts/` | 后端接口冒烟验证 |
| `contracts/` | 共享接口、示例数据与作品格式 |
| `docs/` | 分工、启动、设计、任务与素材规范 |
| `.github/` | Issue / PR 模板、构建工作流 |

## 协作约定

一个任务只有一位负责人；共享接口先约定再改；小分支、小 PR、每 1–2 天合并一次。
A：陈翊轩（框架、整体 UI、导航、登录页 UI、戏台、集成）；B：王浩铭（画布、建模/360°、图鉴与“我的”等剩余客户端功能）；C：季院升（后端与数据接入）。实际截止日期待确认，里程碑先按验收条件推进。
