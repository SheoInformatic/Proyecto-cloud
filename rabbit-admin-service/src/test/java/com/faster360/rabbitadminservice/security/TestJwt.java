package com.faster360.rabbitadminservice.security;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;

/** Utilidad de pruebas: emite JWT firmados con una clave RSA generada en memoria. */
final class TestJwt {

    static final String PROJECT = "cloud-511800";
    static final String TENANT = "OmarNieto-npke9";
    static final String KID = "test-key";

    final KeyPair pair;

    TestJwt() {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            this.pair = g.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    JwksProvider provider() {
        PublicKey pub = pair.getPublic();
        return kid -> KID.equals(kid) ? pub : null;
    }

    static String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    String claims(String email, long expOffset) {
        return claims(email, expOffset, "https://securetoken.google.com/" + PROJECT, PROJECT, TENANT);
    }

    String claims(String email, long expOffset, String iss, String aud, String tenant) {
        long now = Instant.now().getEpochSecond();
        return "{\"iss\":\"" + iss + "\",\"aud\":\"" + aud + "\",\"sub\":\"uid123\",\"email\":\"" + email
                + "\",\"email_verified\":true,\"iat\":" + (now - 5) + ",\"exp\":" + (now + expOffset)
                + ",\"firebase\":{\"tenant\":\"" + tenant + "\",\"sign_in_provider\":\"password\"}}";
    }

    String sign(String alg, String kid, String claimsJson) {
        try {
            String head = b64("{\"alg\":\"" + alg + "\",\"kid\":\"" + kid + "\"}");
            String body = b64(claimsJson);
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initSign(pair.getPrivate());
            sig.update((head + "." + body).getBytes(StandardCharsets.US_ASCII));
            return head + "." + body + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(sig.sign());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    String token(String email, long expOffset) {
        return sign("RS256", KID, claims(email, expOffset));
    }
}
