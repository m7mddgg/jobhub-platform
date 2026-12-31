package com.jobs.jobhub.Config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WebsiteOnlyFilterTest {
    private static int answer(String key, String method, String path, String sent) throws Exception {
        var request = new MockHttpServletRequest(method, path);
        if (sent != null) request.addHeader(WebsiteOnlyFilter.HEADER, sent);
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        new WebsiteOnlyFilter(key).doFilter(request, response, chain);
        assertEquals(response.getStatus() == 200, chain.getRequest() != null);
        return response.getStatus();
    }

    @Test
    void onlyTheWebsiteAndTheHealthCheckReachTheServer() throws Exception {
        assertEquals(200, answer("secret", "POST", "/api/auth/login", "secret"));
        for (String wrong : new String[] {null, "", "other", "secret "}) {
            assertEquals(403, answer("secret", "POST", "/api/auth/login", wrong));
        }
        assertEquals(200, answer("secret", "GET", "/api/auth/session", null));
        assertEquals(403, answer("secret", "POST", "/api/auth/session", null));
        assertEquals(403, answer("secret", "GET", "/api/auth/session/../csrf", null));
        assertEquals(200, answer("", "POST", "/api/auth/login", null));
    }
}
