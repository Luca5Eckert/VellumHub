package com.vellumhub.auth.module.identity.application.port;

import java.util.UUID;

public interface ProfileProvisioner {
    void create(UUID id, String name, String email);
}
