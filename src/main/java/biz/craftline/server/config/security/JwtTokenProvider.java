package biz.craftline.server.config.security;

import biz.craftline.server.feature.usermanagement.domain.model.TokenInfo;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
public class JwtTokenProvider {

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.expiration:604800000}") // 7 days
    private long jwtExpirationInMs;

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes());
    }

    public String generateToken(Authentication authentication) {
        UserDetails userPrincipal = (UserDetails) authentication.getPrincipal();
        Date expiryDate = new Date(System.currentTimeMillis() + jwtExpirationInMs);

        return Jwts.builder()
                .subject(userPrincipal.getUsername())
                .issuedAt(new Date())
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();
    }



    // Helper methods
    private String generateRefreshToken() {
        String refreshToken = UUID.randomUUID().toString();
        return refreshToken;
    }

    public TokenInfo generateTokenWithPermissions(String username, List<String> permissions) {
        return generateTokenWithClaims(username, permissions, List.of(), List.of(), List.of());
    }

    public TokenInfo generateTokenWithClaims(String username, List<String> permissions,
                                              List<String> roles, List<Long> storeIds, List<Long> businessIds) {
        return generateTokenWithClaims(username, permissions, roles, storeIds, businessIds, null, 0);
    }

    public TokenInfo generateTokenWithClaims(String username, List<String> permissions,
                                              List<String> roles, List<Long> storeIds, List<Long> businessIds,
                                              Long userId, long sessionVersion) {
        Date expiryDate = new Date(System.currentTimeMillis() + jwtExpirationInMs);

        String jwt = Jwts.builder()
                .subject(username)
                .claim("permissions", permissions)
                .claim("roles", roles)
                .claim("storeIds", storeIds)
                .claim("businessIds", businessIds)
                .claim("uid", userId)
                .claim("sessionVersion", sessionVersion)
                .issuedAt(new Date())
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();

        String refreshToken = generateRefreshToken();
        return TokenInfo.builder()
                .token(jwt)
                .tokenExpiry(expiryDate.toInstant().getEpochSecond())
                .refreshToken(refreshToken)
                .build();
    }

    public record SessionIdentity(String username, Long userId, Long sessionVersion) {}

    public SessionIdentity readSessionIdentity(String token) {
        Claims claims = Jwts.parser().setSigningKey(getSigningKey()).build()
                .parseClaimsJws(token).getBody();
        Number userId = claims.get("uid", Number.class);
        Number version = claims.get("sessionVersion", Number.class);
        return new SessionIdentity(claims.getSubject(), userId == null ? null : userId.longValue(),
                version == null ? null : version.longValue());
    }

    public String getUsernameFromToken(String token) {
        Claims claims = Jwts.parser()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();

        return claims.getSubject();
    }

    @SuppressWarnings("unchecked")
    public List<String> getPermissionsFromToken(String token) {
        Claims claims = Jwts.parser()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();

        return (List<String>) claims.get("permissions");
    }

    @SuppressWarnings("unchecked")
    public List<String> getRolesFromToken(String token) {
        Claims claims = Jwts.parser()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();

        List<String> roles = (List<String>) claims.get("roles");
        return roles != null ? roles : List.of();
    }

    @SuppressWarnings("unchecked")
    public List<Long> getStoreIdsFromToken(String token) {
        Claims claims = Jwts.parser()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();

        List<?> raw = (List<?>) claims.get("storeIds");
        return raw != null ? raw.stream().map(v -> ((Number) v).longValue()).toList() : List.of();
    }

    @SuppressWarnings("unchecked")
    public List<Long> getBusinessIdsFromToken(String token) {
        Claims claims = Jwts.parser()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();

        List<?> raw = (List<?>) claims.get("businessIds");
        return raw != null ? raw.stream().map(v -> ((Number) v).longValue()).toList() : List.of();
    }

    public boolean validateToken(String authToken) {
        try {
            log.trace("[3-JwtTokenProvider] validateToken: Parsing token signature...");
            Jwts.parser()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(authToken);
            log.trace("[3-JwtTokenProvider] validateToken: SUCCESS - Token signature valid");
            return true;
        } catch (ExpiredJwtException ex) {
            // Expected client condition — not a server fault
            log.debug("[3-JwtTokenProvider] validateToken: expired JWT");
        } catch (MalformedJwtException | UnsupportedJwtException | IllegalArgumentException
                 | io.jsonwebtoken.security.SignatureException ex) {
            log.debug("[3-JwtTokenProvider] validateToken: rejected — {}", ex.getMessage());
        }
        return false;
    }
}
