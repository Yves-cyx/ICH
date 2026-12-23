package com.yingjian.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.yingjian.api.mapper.MemberMapper;
import com.yingjian.api.model.Models.Envelope;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;

@Configuration
public class SecurityConfig {
    static final String ISSUER = "yingjian-feiyi"; // 令牌签发者（同一个 security 包下的 TokenService 可引用）

    @Bean
    SecretKey jwtKey(@Value("${app.jwt-secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalArgumentException("JWT_SECRET 至少需要 32 字节"); // HS256 在规范上要求密钥长度至少 256 位（32 字节）
        return new SecretKeySpec(bytes, "HmacSHA256"); // HS256 算法
    }

    // 收到前端请求时自动校验 Token
    @Bean
    JwtDecoder jwtDecoder(SecretKey key, MemberMapper members) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> versionCheck = jwt -> {
            Object rawVersion = jwt.getClaim("ver");
            if (!(rawVersion instanceof Number versionNumber)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "请重新登录", null));
            }
            long memberId;
            try {
                memberId = Long.parseLong(jwt.getSubject());
            } catch (RuntimeException invalidSubject) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "请重新登录", null));
            }
            Long currentVersion = members.selectTokenVersion(memberId);
            if (currentVersion == null || currentVersion != versionNumber.longValue()) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "请重新登录", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(ISSUER), versionCheck)); // 验证令牌签发者名字与版本号
        return decoder;
    }

    // 把密钥包成 ImmutableSecret，供 TokenService 签发 Token 时使用
    @Bean
    JwtEncoder jwtEncoder(SecretKey key) { return new NimbusJwtEncoder(new ImmutableSecret<>(key)); }

    // BCrypt 密码哈希
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); } // 12 是计算强度（cost）（Spring 默认是 10），每加 1，计算耗时翻倍。

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper json) throws Exception {
        // 统一的 401 响应处理器 unauthorized（未认证）（只要有未登录的请求闯进来，就会自动触发它。）
        AuthenticationEntryPoint unauthorized = (request, response, error) -> {
            response.setStatus(401); // 状态码设为 401
            response.setHeader("WWW-Authenticate", "Bearer"); // 按 HTTP 标准加一个响应头，意思是告诉客户端：“这个接口需要用 Bearer 类型的 Token 来认证”。
            response.setContentType("application/json;charset=UTF-8"); // JSON 格式，编码为 UTF-8
            json.writeValue(response.getOutputStream(), Envelope.error(401, "请重新登录"));
        };
        return http.csrf(csrf -> csrf.disable()) // 关闭 CSRF 防护
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS)) // 开启无状态（STATELESS）会话管理，服务器内存里不存任何用户的登录状态。（因为有 JWT 了）
                .authorizeHttpRequests(rules -> rules
                        // 公开所有人都可以访问的接口
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll() // 公开 Swagger 文档与系统错误页面
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll() // 公开注册与登录接口
                        .requestMatchers(HttpMethod.GET, "/api/heritage", "/api/heritage/*",
                                "/images/heritage/*", "/api/heritage-personality/questions").permitAll() // 公开非遗项目的浏览查询、封面图与兴趣测评题库
                        // 其余所有接口必须登录鉴权
                        .anyRequest().hasAuthority("SCOPE_member"))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized)
                        // 403 权限不足处理
                        .accessDeniedHandler((request, response, error) -> {
                            response.setStatus(403);
                            response.setContentType("application/json;charset=UTF-8");
                            json.writeValue(response.getOutputStream(), Envelope.error(403, "无权访问"));
                        }))
                // 启用 JWT 资源服务器
                .oauth2ResourceServer(oauth -> oauth.authenticationEntryPoint(unauthorized).jwt(jwt -> {}))
                .build();
    }
}
