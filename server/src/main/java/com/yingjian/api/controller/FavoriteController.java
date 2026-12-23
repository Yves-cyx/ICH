package com.yingjian.api.controller;

import com.yingjian.api.model.Models.*;
import com.yingjian.api.service.FavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/favorites")
@SecurityRequirement(name = "bearerAuth") // 在 Swagger 网页中，加了这个注解的接口右侧都会显示一个小锁头。
public class FavoriteController {
    private final FavoriteService favorites; // 1. 声明 Service 层变量

    // 2. Spring 自动把 FavoriteService 注入进来赋给 favorites 变量
    public FavoriteController(FavoriteService favorites) { this.favorites = favorites; }

    @GetMapping
    // @Operation: 给具体某个接口方法贴上一个“中文标题说明”和“唯一的英文 ID”。
    @Operation(operationId = "listMyFavorites", summary = "查询当前账号的收藏") // Swagger 在线文档的注解
    // 在线文档看的一个注解
    @ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true,
            headers = @Header(name = "X-Total-Count", description = "启用分页时返回收藏总数",
                    schema = @Schema(type = "integer", format = "int64")))
    // 查询当前登录用户收藏的非遗列表
    Envelope<List<Heritage>> list(@AuthenticationPrincipal Jwt jwt,
                                  // 用来在 Swagger 在线文档网页上显示参数说明和约束规则。
                                  @Parameter(schema = @Schema(type = "integer", minimum = "1"))
                                  // 提取请求网址 URL 后面的参数（如 ?page=1&size=10）
                                  @RequestParam(required = false) String page,
                                  @Parameter(schema = @Schema(type = "integer", minimum = "1", maximum = "50"))
                                  @RequestParam(required = false) String size,
                                  HttpServletResponse response) {
        HeritagePage result = favorites.list(memberId(jwt), page, size); // 3. 查找(调用 service)
        if (result.totalCount() != null) {
            response.setHeader("X-Total-Count", result.totalCount().toString());
        }
        return Envelope.ok(result.items());
    }

    @PutMapping("/{heritageId}")
    @Operation(operationId = "addMyFavorite", summary = "收藏非遗条目")
    Envelope<Void> add(@AuthenticationPrincipal Jwt jwt,
                       @Parameter(schema = @Schema(minimum = "1")) @PathVariable long heritageId) {
        favorites.add(memberId(jwt), heritageId); // 4. 调用 Service 层的 add 方法
        return Envelope.ok(null);
    }

    @DeleteMapping("/{heritageId}")
    @Operation(operationId = "removeMyFavorite", summary = "取消收藏")
    Envelope<Void> remove(@AuthenticationPrincipal Jwt jwt,
                          @Parameter(schema = @Schema(minimum = "1")) @PathVariable long heritageId) {
        favorites.remove(memberId(jwt), heritageId); // 5. 调用 Service 层的 remove 方法
        return Envelope.ok(null);
    }

    private long memberId(Jwt jwt) {
        // 收藏归属只使用当前令牌中的账号 ID。
        return Long.parseLong(jwt.getSubject());
    }
}
