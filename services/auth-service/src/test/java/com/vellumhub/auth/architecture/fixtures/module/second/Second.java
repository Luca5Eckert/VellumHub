package com.vellumhub.auth.architecture.fixtures.module.second;

import com.vellumhub.auth.architecture.fixtures.module.first.First;

public record Second(First dependency) {}
