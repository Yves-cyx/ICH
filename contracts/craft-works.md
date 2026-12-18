# 工坊作品同步提案

安卓当前支持剪纸、扎染和木活字成品存入手机的工坊作品，也支持导出 PNG。手写木字独立保存在手机字匣。本接口已实现（见 [统一接口文档](../docs/接口文档.md)）。

## 成品数据

| 字段 | 含义 |
| --- | --- |
| `clientId` | 客户端 UUID。一次保存生成一个 ID，同一份作品重试上传时沿用此 ID。 |
| `kind` | `paper_cut`、`tie_dye`、`wood_type` 三种。 |
| `title` | 作品标题。 |
| `createdAt` | 客户端保存时间，采用 UTC 的 ISO 8601 格式。 |
| `schemaVersion` | 成品上传格式版本，首版为 `1`。 |
| `image` | 完整成品，MIME 为 `image/png`。剪纸保留透明背景。 |

本地成品文件名格式为 `<kind>-<clientId>.png`。上传时读取文件即可取得类型和 UUID，文件修改时间可用于成品创建时间。首版用于跨设备查看成品。若后面需要重新编辑，另约定剪切路径、扎结位置和木字布局的 JSON 格式。

## 建议服务端接口

现有 `/api/works` 接收皮影造型数据。工坊成品拟使用独立路径，与现有作品接口一起由「我的作品」读取。

| 方法和路径 | 行为 |
| --- | --- |
| `POST /api/craft-works` | Bearer 登录。用 `multipart/form-data` 上传上述元数据和 PNG，返回服务端 ID、类型、标题和时间。以账号和 `clientId` 做唯一约束，重复提交返回已有作品。 |
| `GET /api/craft-works` | 查询当前账号的工坊作品，可按 `kind` 筛选并分页。 |
| `GET /api/craft-works/{id}/image` | 查询所属账号可以查看的 PNG。 |
| `DELETE /api/craft-works/{id}` | 删除当前账号拥有的云端作品。安卓本机如要删除，可另提供本地删除操作。 |

MySQL 保存作品 ID、所属账号、作品元数据以及图片存储位置（`craft_work` 表）。PNG 保存在服务端文件存储（默认 `./data/craft-works`，可通过 `CRAFT_WORKS_DIR` 配置），服务端查询从认证信息读取账号 ID。默认限制为单张 PNG 不超过 10 MB（`CRAFT_WORKS_MAX_FILE_BYTES`）、每账号最多 50 件（`CRAFT_WORKS_MAX_PER_MEMBER`）；首次上传返回 HTTP 201，同一账号重复提交同一 `clientId` 返回 HTTP 200 与已有作品。安卓当前可以离线保存，在「我的作品 → 本机」预览时主动点击「上传云端」，并在「云端」查看或删除。
