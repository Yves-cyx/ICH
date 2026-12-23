package com.yingjian.api.controller;

import com.yingjian.api.model.Models.CraftWorkCard;
import com.yingjian.api.model.Models.CraftWorkPage;
import com.yingjian.api.model.Models.CraftWorkUpload;
import com.yingjian.api.model.Models.Envelope;
import com.yingjian.api.service.CraftWorkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/craft-works")
@SecurityRequirement(name = "bearerAuth")
public class CraftWorkController {
    private final CraftWorkService craftWorks;

    public CraftWorkController(CraftWorkService craftWorks) { this.craftWorks = craftWorks; }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(operationId = "uploadCraftWork", summary = "上传工坊成品 PNG（按 clientId 幂等）")
    @ApiResponse(responseCode = "201", description = "新建成功", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "重复提交返回已有作品", useReturnTypeSchema = true)
    ResponseEntity<Envelope<CraftWorkCard>> upload(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam("clientId") String clientId,
            @RequestParam("kind") String kind,
            @RequestParam("title") String title,
            @RequestParam("createdAt") String createdAt,
            @RequestParam("schemaVersion") Integer schemaVersion,
            @RequestPart("image") MultipartFile image) {
        CraftWorkUpload result = craftWorks.upload(memberId(jwt), clientId, kind, title, createdAt, schemaVersion, image);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(Envelope.ok(result.work()));
    }

    @GetMapping
    @Operation(operationId = "listCraftWorks", summary = "查询当前账号的工坊作品，可按类型筛选和分页")
    @ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true,
            headers = @Header(name = "X-Total-Count", description = "启用分页时返回筛选后的总条数",
                    schema = @Schema(type = "integer", format = "int64")))
    Envelope<List<CraftWorkCard>> list(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(schema = @Schema(allowableValues = {"paper_cut", "tie_dye", "wood_type"}))
            @RequestParam(required = false) String kind,
            @Parameter(schema = @Schema(type = "integer", minimum = "1"))
            @RequestParam(required = false) String page,
            @Parameter(schema = @Schema(type = "integer", minimum = "1", maximum = "50"))
            @RequestParam(required = false) String size,
            HttpServletResponse response) {
        CraftWorkPage result = craftWorks.list(memberId(jwt), kind, page, size);
        if (result.totalCount() != null) {
            response.setHeader("X-Total-Count", result.totalCount().toString());
        }
        return Envelope.ok(result.items());
    }

    @GetMapping("/{id}/image")
    @Operation(operationId = "getCraftWorkImage", summary = "读取当前账号工坊作品的 PNG 图片")
    @ApiResponse(responseCode = "200", description = "图片内容",
            content = @Content(mediaType = MediaType.IMAGE_PNG_VALUE, schema = @Schema(type = "string", format = "binary")))
    ResponseEntity<Resource> image(@AuthenticationPrincipal Jwt jwt,
                                   @Parameter(schema = @Schema(minimum = "1")) @PathVariable long id) {
        Resource resource = craftWorks.loadImage(memberId(jwt), id);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"craft-" + id + ".png\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "deleteCraftWork", summary = "删除当前账号的云端工坊作品")
    Envelope<Void> delete(@AuthenticationPrincipal Jwt jwt,
                          @Parameter(schema = @Schema(minimum = "1")) @PathVariable long id) {
        craftWorks.delete(memberId(jwt), id);
        return Envelope.ok(null);
    }

    private long memberId(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
}
