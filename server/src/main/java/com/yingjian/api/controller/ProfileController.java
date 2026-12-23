package com.yingjian.api.controller;

import com.yingjian.api.model.Models.*;
import com.yingjian.api.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me")
@SecurityRequirement(name = "bearerAuth")
public class ProfileController {
    private final MemberService members;
    public ProfileController(MemberService members) { this.members = members; }

    @GetMapping
    @Operation(operationId = "getMyProfile", summary = "读取个人资料")
    Envelope<Profile> get(@AuthenticationPrincipal Jwt jwt) {
        return Envelope.ok(members.profile(Long.parseLong(jwt.getSubject())));
    }

    @PutMapping
    @Operation(operationId = "updateMyProfile", summary = "编辑昵称与简介")
    Envelope<Profile> update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileInput input) {
        return Envelope.ok(members.update(Long.parseLong(jwt.getSubject()), input));
    }

    @PutMapping("/password")
    @Operation(operationId = "changeMyPassword", summary = "修改当前账号密码")
    Envelope<Void> changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasswordChange input) {
        members.changePassword(Long.parseLong(jwt.getSubject()), input);
        return Envelope.ok(null);
    }
}
