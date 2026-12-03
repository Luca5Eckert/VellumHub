package com.vellumhub.auth.module.identity.domain.port;

import java.util.List;
import java.util.UUID;

public interface OnboardingIdentityRepository {
    boolean insertPending(UUID id, String name, String email, String encodedPassword);

    /** Returns true when the identity is active after this call. */
    boolean activate(UUID id);

    List<PendingIdentity> pending(int limit);

    record PendingIdentity(UUID id, String displayName, String email) {}
}
