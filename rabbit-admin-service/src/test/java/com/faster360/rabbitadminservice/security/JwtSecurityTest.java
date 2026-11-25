package com.faster360.rabbitadminservice.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class JwtSecurityTest {

    private static final String ADMIN = "om.nieto@duocuc.cl";
    private static final String API = "/api/admin/queues";

    private final TestJwt jwt = new TestJwt();
    private final GoogleJwtVerifier verifier = new GoogleJwtVerifier(
            jwt.provider(), TestJwt.PROJECT, "OmarNieto-npke9,SergioVelasquez-dnfj9", java.time.Clock.systemUTC());
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(new JwtAdminValidator(verifier, ADMIN));

    private int call(String method, String uri, String authHeader, FilterChain chain) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(method, uri);
        if (authHeader != null) req.addHeader("Authorization", authHeader);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, chain);
        return res.getStatus();
    }

    @Test
    void adminWithValidSignedTokenIsAllowed() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        assertEquals(200, call("DELETE", API + "/x", "Bearer " + jwt.token(ADMIN, 3600), chain));
        verify(chain).doFilter(any(), any());
    }

    @Test
    void missingTokenIs401() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        assertEquals(401, call("GET", API, null, chain));
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void expiredTokenIs401() throws Exception {
        assertEquals(401, call("GET", API, "Bearer " + jwt.token(ADMIN, -10), mock(FilterChain.class)));
    }

    @Test
    void forgedTokenWithFakeSignatureIs401() throws Exception {
        String[] p = jwt.token(ADMIN, 3600).split("\\.");
        String forged = p[0] + "." + p[1] + ".c2ln";
        FilterChain chain = mock(FilterChain.class);
        assertEquals(401, call("DELETE", API + "/x", "Bearer " + forged, chain));
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void tokenSignedByAnotherKeyIs401() throws Exception {
        assertEquals(401, call("GET", API, "Bearer " + new TestJwt().token(ADMIN, 3600), mock(FilterChain.class)));
    }

    @Test
    void algNoneIs401() throws Exception {
        String t = jwt.sign("none", TestJwt.KID, jwt.claims(ADMIN, 3600));
        assertEquals(401, call("GET", API, "Bearer " + t, mock(FilterChain.class)));
    }

    @Test
    void untrustedIssuerIs401() throws Exception {
        String t = jwt.sign("RS256", TestJwt.KID, jwt.claims(ADMIN, 3600, "https://evil.example.com", TestJwt.PROJECT, TestJwt.TENANT));
        assertEquals(401, call("GET", API, "Bearer " + t, mock(FilterChain.class)));
    }

    @Test
    void validNonAdminIs403() throws Exception {
        String t = jwt.token("sergiomarcelo3672@gmail.com", 3600);
        assertEquals(403, call("DELETE", API + "/x", "Bearer " + t, mock(FilterChain.class)));
    }

    @Test
    void unusualPathsAreAlsoProtected() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        assertEquals(401, call("DELETE", "/api;x=1/x", null, chain));
        assertEquals(401, call("DELETE", "//api/x", null, chain));
        assertEquals(401, call("GET", "/otra-ruta", null, chain));
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void preflightIsNotBlocked() throws Exception {
        assertEquals(200, call("OPTIONS", API, null, mock(FilterChain.class)));
    }
}
