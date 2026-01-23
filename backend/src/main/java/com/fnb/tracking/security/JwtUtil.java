package com.fnb.tracking.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Map;
import java.util.function.Function;

@Component
public class JwtUtil {
    @Value("${jwt.secret}")
    private String secret;
    
    @Value("${jwt.expiration}")
    private Long expiration;
    
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes());
    }
    
    public String generateToken(String username, String role) {
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getSigningKey())
                .compact();
    }
    
    public String generateToken(Map<String, Object> claims, String subject, Integer expiryInMinutes) {
        if (subject == null || subject.isEmpty()) {
            throw new IllegalArgumentException("Cannot generate JWT: no subject found");
        }
        
        long now = System.currentTimeMillis();
        var builder = Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuedAt(new Date(now))
                .signWith(getSigningKey());
        
        if (expiryInMinutes != null && expiryInMinutes > 0) {
            builder.expiration(new Date(now + expiryInMinutes * 60_000L));
        }
        
        return builder.compact();
    }
    
    public boolean isTokenValid(String token) {
        if (token == null || token.isBlank()) return false;
        try {
            Claims claims = extractAllClaims(token);
            Date expiration = claims.getExpiration();
            if (expiration != null && expiration.before(new Date())) {
                return false;
            }
            return claims.getSubject() != null;
        } catch (Exception e) {
            return false;
        }
    }
    
    public String getJwtFromBearerToken(String bearerToken) {
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
    
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }
    
    public String extractRole(String token) {
        return extractClaim(token, claims -> claims.get("role", String.class));
    }
    
    public String extractFNumber(String token) {
        // First try to get from claims (stored as lowercase)
        Claims claims = extractAllClaims(token);
        String fNumber = claims.get("fNumber", String.class);
        if (fNumber != null && !fNumber.isEmpty()) {
            return fNumber.toLowerCase(); // Normalize to lowercase
        }
        // Fallback to subject (might be uppercase)
        String subject = claims.getSubject();
        if (subject != null && !subject.isEmpty()) {
            return subject.toLowerCase(); // Normalize to lowercase
        }
        throw new IllegalArgumentException("F-number not found in token");
    }
    
    public String extractDisplayName(String token) {
        Claims claims = extractAllClaims(token);
        // Try displayName first, then commonName, then fallback to F-number
        String displayName = claims.get("displayName", String.class);
        if (displayName != null && !displayName.isEmpty()) {
            return displayName;
        }
        String commonName = claims.get("commonName", String.class);
        if (commonName != null && !commonName.isEmpty()) {
            return commonName;
        }
        // Fallback to F-number if no name is available
        return extractFNumber(token);
    }
    
    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }
    
    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }
    
    public Claims extractAllClaims(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("JWT token cannot be null or blank");
        }
        try {
            return Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid or expired JWT token", e);
        }
    }
    
    public Boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }
    
    public Boolean validateToken(String token, String username) {
        final String extractedUsername = extractUsername(token);
        return (extractedUsername.equals(username) && !isTokenExpired(token));
    }
}
