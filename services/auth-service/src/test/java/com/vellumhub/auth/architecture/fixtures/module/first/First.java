package com.vellumhub.auth.architecture.fixtures.module.first;

import com.vellumhub.auth.architecture.fixtures.module.second.Second;

public record First(Second dependency) {}
