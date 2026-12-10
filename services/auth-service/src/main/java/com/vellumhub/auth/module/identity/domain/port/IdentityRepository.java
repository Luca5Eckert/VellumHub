package com.vellumhub.auth.module.identity.domain.port;

import com.vellumhub.auth.module.identity.domain.model.IdentityRole;
import java.util.Optional;
import java.util.UUID;

public interface IdentityRepository {
    Optional<Identity> findByLogin(String login);

    int createIfAbsent(UUID id, String login, String encodedPassword, IdentityRole role);

    Optional<Identity> findById(UUID id);

    void linkVerifiedGoogle(UUID userId, String issuer, String subject);

    record Identity(UUID id, String login, String passwordHash, IdentityRole role, boolean active) { }
}
