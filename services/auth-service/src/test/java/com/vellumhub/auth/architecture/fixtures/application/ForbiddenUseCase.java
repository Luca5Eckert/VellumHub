package com.vellumhub.auth.architecture.fixtures.application;

import com.vellumhub.auth.architecture.fixtures.infrastructure.ForbiddenAdapter;

public record ForbiddenUseCase(ForbiddenAdapter adapter) {}
