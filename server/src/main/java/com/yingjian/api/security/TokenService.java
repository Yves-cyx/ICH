package com.yingjian.api.security;

// 在用户登录或注册成功后，签发一张 JWT（JSON Web Token）身份凭证

import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class TokenService {
    private final JwtEncoder encoder; // Spring Security OAuth2 提供的 JWT 编码器，通过构造器注入。它底层的密钥通常是在 SecurityConfig 里配置好的 Bean。

    public TokenService(JwtEncoder encoder) { this.encoder = encoder; }

    public String issue(long memberId, long tokenVersion) {
        // 组装 Payload
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.ISSUER) // issuer，令牌签发者
                .subject(Long.toString(memberId)) // 令牌归属人
                .issuedAt(now) // 签发时间
                .expiresAt(now.plusSeconds(43200)) // 43200 秒之后过期，12 小时
                .claim("scope", "member") // scope，权限范围
                .claim("ver", tokenVersion) // ver，令牌版本号（改密后递增以失效旧令牌）
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
