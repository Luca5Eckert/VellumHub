package com.vellumhub.auth.module.identity.domain.port;

import java.time.Instant;
import java.util.UUID;

public interface GoogleLinkChallengeRepository {
    void issue(String sessionId, UUID userId, String nonce, Instant expiresAt);

    String consume(String sessionId, UUID userId);
}
