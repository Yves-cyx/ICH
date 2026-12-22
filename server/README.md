# 后端工作区

负责人：C 季院升。后端使用 Spring Boot、MyBatis-Plus 和 MySQL。

数据库初始化、环境变量、启动命令和接口验证见 [影间非遗运行指南](../docs/影间非遗运行指南.md)。接口以 [OpenAPI](../docs/openapi.json) 为准。

兴趣画像的 `POST /api/ai/interest-recommendation` 使用账号的 Bearer 令牌。请求包含主倾向、可选次倾向、最多 20 个收藏项目 ID 和最多 3 个候选场馆编号。接口从图鉴读取收藏标题，返回一段观展建议。设置服务端环境变量 `DEEPSEEK_API_KEY` 后启用，缺少 Key 或服务暂时不可用时返回空建议，安卓继续显示本机匹配结果。

「小影问答」使用 `POST /api/ai/chat` 和账号的 Bearer 令牌。服务端部署本版本后设置现有环境变量 `DEEPSEEK_API_KEY`，重启服务即可启用。Android 通过 `FEIYI_API_URL` 连接部署地址，用户登录后可从「我的」进入。接口接收 `messages` 数组，每项包含 `role` 和 `content`。按 `user`、`assistant` 交替提交，最后一条为 `user`，最多 13 条。成功时返回 `data.content` 和 `data.truncated`。服务未配置时返回 HTTP 503。
