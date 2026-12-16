package com.faster360.orderservice.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtTokenValidatorTest {

    private final TestJwt jwt = new TestJwt();
    private final GoogleJwtVerifier verifier = new GoogleJwtVerifier(
            jwt.provider(), TestJwt.PROJECT, "OmarNieto-npke9,SergioVelasquez-dnfj9", java.time.Clock.systemUTC());
    private final JwtTokenValidator validator =
            new JwtTokenValidator(verifier, "om.nieto@duocuc.cl", "operador@duocuc.cl");

    @Test
    void rolesComeFromConfiguration() {
        assertEquals(Role.ADMIN, validator.authenticate(jwt.token("om.nieto@duocuc.cl", 3600)).orElseThrow().role());
        assertEquals(Role.OPERADOR, validator.authenticate(jwt.token("operador@duocuc.cl", 3600)).orElseThrow().role());
        assertEquals(Role.CLIENTE, validator.authenticate(jwt.token("sergiomarcelo3672@gmail.com", 3600)).orElseThrow().role());
    }

    @Test
    void forgedOrExpiredTokensAreRejected() {
        String[] p = jwt.token("om.nieto@duocuc.cl", 3600).split("\\.");
        assertTrue(validator.authenticate(p[0] + "." + p[1] + ".c2ln").isEmpty());
        assertTrue(validator.authenticate(jwt.token("om.nieto@duocuc.cl", -10)).isEmpty());
        assertTrue(validator.authenticate(null).isEmpty());
    }

    @Test
    void roleHierarchy() {
        assertTrue(Role.ADMIN.atLeast(Role.OPERADOR));
        assertTrue(Role.OPERADOR.atLeast(Role.CLIENTE));
        assertTrue(!Role.CLIENTE.atLeast(Role.OPERADOR));
    }
}
