package com.yingjian.api.controller;

import com.yingjian.api.model.Models.*;
import com.yingjian.api.service.WorkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/works")
@SecurityRequirement(name = "bearerAuth")
public class WorkController {
    private final WorkService works;
    public WorkController(WorkService works) { this.works = works; }

    @GetMapping
    @Operation(operationId = "listMyWorks", summary = "查询当前账号的皮影作品")
    Envelope<List<WorkCard>> list(@AuthenticationPrincipal Jwt jwt) {
        return Envelope.ok(works.list(Long.parseLong(jwt.getSubject())));
    }

    @PostMapping
    @Operation(operationId = "createWork", summary = "保存新的皮影作品")
    @ResponseStatus(HttpStatus.CREATED)
    Envelope<WorkCard> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WorkInput input) {
        return Envelope.ok(works.create(Long.parseLong(jwt.getSubject()), input));
    }

    @PutMapping("/{id}")
    @Operation(operationId = "updateWork", summary = "更新当前账号的皮影作品")
    Envelope<WorkCard> update(@AuthenticationPrincipal Jwt jwt,
                              @Parameter(schema = @Schema(minimum = "1")) @PathVariable long id,
                              @Valid @RequestBody WorkInput input) {
        return Envelope.ok(works.update(Long.parseLong(jwt.getSubject()), id, input));
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "deleteWork", summary = "删除当前账号的皮影作品")
    Envelope<Void> delete(@AuthenticationPrincipal Jwt jwt,
                          @Parameter(schema = @Schema(minimum = "1")) @PathVariable long id) {
        works.delete(Long.parseLong(jwt.getSubject()), id);
        return Envelope.ok(null);
    }
}
