package com.faster360.rabbitadminservice.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleJwtVerifierTest {

    private static final String EMAIL = "om.nieto@duocuc.cl";
    private static final String ISS = "https://securetoken.google.com/" + TestJwt.PROJECT;

    private final TestJwt jwt = new TestJwt();
    private final GoogleJwtVerifier verifier = new GoogleJwtVerifier(
            jwt.provider(), TestJwt.PROJECT, "OmarNieto-npke9,SergioVelasquez-dnfj9", java.time.Clock.systemUTC());

    private void rejects(String token, String reasonPart) {
        var ex = assertThrows(GoogleJwtVerifier.InvalidTokenException.class, () -> verifier.verify(token));
        assertTrue(ex.getMessage().contains(reasonPart), ex.getMessage());
    }

    @Test
    void validSignedTokenIsAccepted() throws Exception {
        var c = verifier.verify(jwt.token(EMAIL, 3600));
        assertEquals(EMAIL, c.email());
        assertEquals("OmarNieto-npke9", c.tenant());
    }

    @Test
    void tamperedPayloadIsRejected() {
        String t = jwt.token("sergiomarcelo3672@gmail.com", 3600);
        String[] p = t.split("\\.");
        String forged = p[0] + "." + TestJwt.b64(jwt.claims(EMAIL, 3600)) + "." + p[2];
        rejects(forged, "Firma inválida");
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        rejects(new TestJwt().token(EMAIL, 3600), "Firma inválida");
    }

    @Test
    void unknownKidIsRejected() {
        rejects(jwt.sign("RS256", "otra", jwt.claims(EMAIL, 3600)), "Clave de firma desconocida");
    }

    @Test
    void nonRs256AlgorithmsAreRejected() {
        rejects(jwt.sign("none", TestJwt.KID, jwt.claims(EMAIL, 3600)), "Algoritmo");
        rejects(jwt.sign("HS256", TestJwt.KID, jwt.claims(EMAIL, 3600)), "Algoritmo");
    }

    @Test
    void fakeSignatureIsRejected() {
        String[] p = jwt.token(EMAIL, 3600).split("\\.");
        rejects(p[0] + "." + p[1] + ".c2ln", "Firma inválida");
    }

    @Test
    void expiredTokenIsRejected() {
        rejects(jwt.token(EMAIL, -10), "expirado");
    }

    @Test
    void wrongIssuerOrAudienceIsRejected() {
        rejects(jwt.sign("RS256", TestJwt.KID, jwt.claims(EMAIL, 3600, "https://evil.example.com", TestJwt.PROJECT, TestJwt.TENANT)), "Emisor");
        rejects(jwt.sign("RS256", TestJwt.KID, jwt.claims(EMAIL, 3600, ISS, "otro-proyecto", TestJwt.TENANT)), "Audiencia");
    }

    @Test
    void unauthorizedTenantIsRejected() {
        rejects(jwt.sign("RS256", TestJwt.KID, jwt.claims(EMAIL, 3600, ISS, TestJwt.PROJECT, "TenantAjeno-x1")), "Tenant");
    }

    @Test
    void garbageIsRejected() {
        rejects("", "ausente");
        rejects("a.b", "Estructura");
        rejects("%%%.%%%.%%%", "no procesable");
    }

    @Test
    void jwkParsingBuildsRsaKeys() throws Exception {
        var pub = (java.security.interfaces.RSAPublicKey) jwt.pair.getPublic();
        String n = Base64.getUrlEncoder().withoutPadding().encodeToString(pub.getModulus().toByteArray());
        String e = Base64.getUrlEncoder().withoutPadding().encodeToString(pub.getPublicExponent().toByteArray());
        var keys = HttpJwksProvider.parse("{\"keys\":[{\"kty\":\"RSA\",\"kid\":\"k1\",\"n\":\"" + n + "\",\"e\":\"" + e + "\"},{\"kty\":\"EC\",\"kid\":\"x\"}]}");
        assertEquals(1, keys.size());
        assertEquals(pub.getModulus(), ((java.security.interfaces.RSAPublicKey) keys.get("k1")).getModulus());
    }
}
