package com.vellumhub.auth.module.identity.domain.port;

import java.util.UUID;

public interface FederatedIdentityRepository {
    UUID resolveOrCreate(String issuer, String subject, String email, String name, UUID proposedId);

    UUID findLinked(String issuer, String subject);

    IdentityState state(UUID id);

    int activate(UUID id);

    record IdentityState(boolean active, String provisioning, String email, String name) { }

    class FederationConflictException extends RuntimeException { }
}
