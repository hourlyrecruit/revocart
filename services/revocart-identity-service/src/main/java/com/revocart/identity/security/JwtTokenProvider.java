package com.revocart.identity.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.revocart.identity.config.IdentityProperties;
import com.revocart.identity.entity.UserAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Generates and signs RS256 JWT access tokens containing strictly non-PII authorization claims,
 * and exposes the corresponding public JWK Set for Gateway and peer-service verification.
 */
@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);

    private final IdentityProperties properties;
    private final RSAKey rsaKey;
    private final Environment environment;

    public JwtTokenProvider(IdentityProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
        this.rsaKey = initializeRsaKey(properties.getJwt());
    }

    public String issueAccessToken(UserAccount user, List<String> roles, List<String> permissions) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(properties.getJwt().getAccessTokenTtl());

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(properties.getJwt().getIssuer())
                .subject(user.getId().toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiresAt))
                .claim("roles", roles)
                .claim("permissions", permissions)
                .claim("isInternalStaff", user.isInternalStaff())
                .claim("tokenVersion", user.getTokenVersion())
                .build();

        try {
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .keyID(rsaKey.getKeyID())
                    .type(JOSEObjectType.JWT)
                    .build();
            SignedJWT signedJwt = new SignedJWT(header, claims);
            signedJwt.sign(new RSASSASigner(rsaKey.toRSAPrivateKey()));
            return signedJwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign access token", ex);
        }
    }

    public long getAccessTokenTtlSeconds() {
        return properties.getJwt().getAccessTokenTtl().toSeconds();
    }

    public RSAPublicKey getPublicKey() {
        try {
            return rsaKey.toRSAPublicKey();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to extract RSA public key", ex);
        }
    }

    public String getIssuer() {
        return properties.getJwt().getIssuer();
    }

    public Map<String, Object> getJwkSetJson() {
        return new JWKSet(rsaKey.toPublicJWK()).toJSONObject();
    }

    private RSAKey initializeRsaKey(IdentityProperties.Jwt jwtConfig) {
        boolean hasKeys = jwtConfig.getPrivateKeyPem() != null && !jwtConfig.getPrivateKeyPem().isBlank()
                && jwtConfig.getPublicKeyPem() != null && !jwtConfig.getPublicKeyPem().isBlank();
        if (!hasKeys) {
            boolean productionProfile = false;
            for (String profile : environment.getActiveProfiles()) {
                if ("prod".equalsIgnoreCase(profile) || "production".equalsIgnoreCase(profile)
                        || "staging".equalsIgnoreCase(profile)) {
                    productionProfile = true;
                    break;
                }
            }
            boolean requireConfigured = jwtConfig.isRequireConfiguredKeys() || productionProfile;
            if (requireConfigured) {
                throw new IllegalStateException(
                        "JWT key pair is required when revocart.identity.jwt.require-configured-keys=true "
                                + "or a production/staging profile is active. "
                                + "Set revocart.identity.jwt.private-key-pem/public-key-pem.");
            }
        }
        try {
            if (hasKeys) {
                RSAPublicKey publicKey = parsePublicKey(jwtConfig.getPublicKeyPem());
                RSAPrivateKey privateKey = parsePrivateKey(jwtConfig.getPrivateKeyPem());
                return new RSAKey.Builder(publicKey)
                        .privateKey(privateKey)
                        .keyUse(KeyUse.SIGNATURE)
                        .algorithm(JWSAlgorithm.RS256)
                        .keyID(jwtConfig.getKeyId())
                        .build();
            }

            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keyPair = generator.generateKeyPair();
            log.warn("No JWT key pair configured under revocart.identity.jwt; generating an ephemeral RSA key. "
                    + "Access tokens will stop working after a restart. Set the PEM key properties for any shared environment.");
            return new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                    .privateKey((RSAPrivateKey) keyPair.getPrivate())
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyID(jwtConfig.getKeyId())
                    .build();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize RS256 signing key", ex);
        }
    }

    private RSAPublicKey parsePublicKey(String pem) throws Exception {
        String normalized = pem.replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s+", "");
        byte[] decoded = Base64.getDecoder().decode(normalized);
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(decoded));
    }

    private RSAPrivateKey parsePrivateKey(String pem) throws Exception {
        String normalized = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s+", "");
        byte[] decoded = Base64.getDecoder().decode(normalized);
        return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(decoded));
    }
}
