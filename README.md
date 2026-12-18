# ICH · 非遗图鉴与互动体验

三人协作的 Android 课程项目。以 **非遗图鉴、互动体验、我的** 为三个入口，让用户了解非遗、动手体验并保存作品。

## 从这里开始

1. 阅读 [项目方案](项目.md)，确认首版范围。
2. 阅读 [三人分工](docs/分工.md)，了解 A / B / C 的修改边界。
3. 按 [影间非遗运行指南](docs/影间非遗运行指南.md) 初始化数据库、启动服务和运行 Android 应用。
4. 查看 [功能清单](docs/功能清单.md) 和 [统一接口文档](docs/接口文档.md)，了解完成状态和联调方式。
5. 按 [协作流程](CONTRIBUTING.md) 开分支、提 PR、合并交接。

## 集成版离线检查

主应用可直接以访客身份进入「体验」，选择原皮影戏台、花果山水帘洞、3D 展馆、创作或手作工坊。首次离线安装没有图鉴缓存，查看在线目录、登录和云端作品需要后端。

在仓库根目录运行以下 PowerShell 命令即可检查 11 个核心接口和保留的 3 个收藏接口，并构建三个版本。首次构建需要下载依赖。

```powershell
py -3 scripts/check-api.py
Set-Location android
.\gradlew.bat :app:assembleDebug :app:assembleWaterfallPreview :app:assembleRelease
.\gradlew.bat :app:testDebugUnitTest :app:testWaterfallPreviewUnitTest :app:testReleaseUnitTest
```

APK 位于 `android/app/build/outputs/apk/`。主应用 Debug 和 Release 共用包名。Release 默认未签名，安装前需签名。独立版 `waterfallPreview` 使用单独的包名，可以与主应用并存。

## 水帘洞手势戏台测试

测试手机可安装独立预览包，无需登录。参见[真机测试流程与排错](docs/水帘洞真机测试.md)和[构建及素材说明](docs/水帘洞手势戏台.md)。

## 当前状态

- Android 客户端提供账号注册和登录、非遗目录与详情、皮影戏台和展馆、皮影设计和个人作品管理。
- 后端使用 Spring Boot 和 MySQL，已支持 56 条非遗目录（7–56 号附[官方来源](docs/非遗数据来源.md)与公开封面图）、搜索分页和账号收藏。已有数据库可重跑 [初始化脚本](database/init.sql) 兼容升级，已有账号、收藏和作品数据会保留。
- 已实现的接口声明见 [OpenAPI 快照](docs/openapi.json)，开发和联调使用 [统一 OpenAPI](docs/openapi-contract.json)。其中 `planned` 表示规划项。图鉴搜索和收藏页面继续使用本机数据，服务端搜索与账号收藏已提供 Android 数据层方法。`contracts/` 保留团队早期接口草案和示例数据。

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
