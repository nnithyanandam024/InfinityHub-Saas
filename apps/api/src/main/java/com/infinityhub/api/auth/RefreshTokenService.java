package com.infinityhub.api.auth;

import com.infinityhub.api.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final long refreshExpirationMs;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            @Value("${infinityhub.jwt.refresh-token-expiration-ms:604800000}") long refreshExpirationMs) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    @Transactional
    public String issueNewFamilyToken(String userId) {
        String familyId = "fam-" + UUID.randomUUID();
        return createToken(userId, familyId);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public RotationResult rotate(String rawRefreshToken) {
        String hash = sha256(rawRefreshToken);
        RefreshTokenEntity existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        if (existing.isRevoked()) {
            // Replay / reuse detected -> revoke entire token family
            refreshTokenRepository.revokeFamily(existing.getFamilyId());
            throw new ApiException(HttpStatus.UNAUTHORIZED,
                    "Refresh token reuse detected. Session family revoked.");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token expired");
        }

        String nextId = "rt-" + UUID.randomUUID();
        String nextRawToken = generateOpaqueToken();
        RefreshTokenEntity nextEntity = new RefreshTokenEntity();
        nextEntity.setId(nextId);
        nextEntity.setUserId(existing.getUserId());
        nextEntity.setFamilyId(existing.getFamilyId());
        nextEntity.setTokenHash(sha256(nextRawToken));
        nextEntity.setExpiresAt(Instant.now().plusMillis(refreshExpirationMs));
        nextEntity.setRevoked(false);
        refreshTokenRepository.save(nextEntity);

        existing.setRevoked(true);
        existing.setReplacedById(nextId);
        refreshTokenRepository.save(existing);

        return new RotationResult(existing.getUserId(), nextRawToken);
    }

    @Transactional
    public void revoke(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) return;
        refreshTokenRepository.findByTokenHash(sha256(rawRefreshToken)).ifPresent(token -> {
            refreshTokenRepository.revokeFamily(token.getFamilyId());
        });
    }

    private String createToken(String userId, String familyId) {
        String raw = generateOpaqueToken();
        RefreshTokenEntity entity = new RefreshTokenEntity();
        entity.setId("rt-" + UUID.randomUUID());
        entity.setUserId(userId);
        entity.setFamilyId(familyId);
        entity.setTokenHash(sha256(raw));
        entity.setExpiresAt(Instant.now().plusMillis(refreshExpirationMs));
        entity.setRevoked(false);
        refreshTokenRepository.save(entity);
        return raw;
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[48];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public record RotationResult(String userId, String newRefreshToken) {
    }
}
