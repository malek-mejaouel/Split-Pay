package tn.esprit.splitpay.user.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The backend validates Keycloak JWTs with their signature and expiry, using the
 * realm's public keys (JWKS). These tests pin that behaviour: a token signed by a
 * key that is not the realm's, or an expired token, is rejected.
 */
class JwtSignatureAndExpiryTest {

    @Test
    void tokenSignedByTheRealmKey_isAccepted() throws JOSEException {
        RSAKey realmKey = new RSAKeyGenerator(2048).keyID("realm-key").generate();
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(realmKey.toRSAPublicKey()).build();

        Jwt decoded = decoder.decode(signedToken(realmKey, "kc-1", Instant.now().plusSeconds(300)));

        assertThat(decoded.getSubject()).isEqualTo("kc-1");
    }

    @Test
    void tokenSignedByAnotherKey_isRejected() throws JOSEException {
        RSAKey realmKey = new RSAKeyGenerator(2048).keyID("realm-key").generate();
        RSAKey rogueKey = new RSAKeyGenerator(2048).keyID("realm-key").generate();
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(realmKey.toRSAPublicKey()).build();

        String forged = signedToken(rogueKey, "kc-1", Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredToken_isRejected() throws JOSEException {
        RSAKey realmKey = new RSAKeyGenerator(2048).keyID("realm-key").generate();
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(realmKey.toRSAPublicKey()).build();

        String expired = signedToken(realmKey, "kc-1", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> decoder.decode(expired)).isInstanceOf(JwtException.class);
    }

    private static String signedToken(RSAKey key, String subject, Instant expiry) throws JOSEException {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(subject)
                .issuer("http://localhost:8180/realms/splitpay")
                .issueTime(Date.from(Instant.now().minusSeconds(5)))
                .expirationTime(Date.from(expiry))
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
}
