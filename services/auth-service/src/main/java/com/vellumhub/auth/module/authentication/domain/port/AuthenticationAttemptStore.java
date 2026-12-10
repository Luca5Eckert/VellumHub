package com.vellumhub.auth.module.authentication.domain.port;

public interface AuthenticationAttemptStore {
    Integer recordAttempt(String remoteHash, long windowStart);
}
