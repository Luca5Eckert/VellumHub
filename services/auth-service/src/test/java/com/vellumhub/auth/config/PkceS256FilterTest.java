package com.vellumhub.auth.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class PkceS256FilterTest {
    @Test
    void rejectsPlainCodeChallengeBeforeTheAuthorizationChain() throws Exception {
        var request = authorizationRequest("plain");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        new PkceS256Filter().doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void forwardsS256CodeChallengeToTheAuthorizationChain() throws Exception {
        var request = authorizationRequest("S256");
        var chain = new MockFilterChain();

        new PkceS256Filter().doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
    }

    private MockHttpServletRequest authorizationRequest(String method) {
        var request = new MockHttpServletRequest("GET", "/oauth2/authorize");
        request.setServletPath("/oauth2/authorize");
        request.setParameter("response_type", "code");
        request.setParameter("code_challenge", "challenge");
        request.setParameter("code_challenge_method", method);
        return request;
    }
}
