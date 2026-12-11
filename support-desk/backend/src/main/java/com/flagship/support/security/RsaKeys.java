package com.flagship.support.security;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads the RS256 key pair from configuration (PEM, optionally base64-wrapped so it fits in
 * an env var) or generates an ephemeral pair for local development.
 */
public final class RsaKeys {

    private static final Logger log = LoggerFactory.getLogger(RsaKeys.class);

    private RsaKeys() {
    }

    public static KeyPair load(String privateKey, String publicKey) {
        boolean hasPrivate = privateKey != null && !privateKey.isBlank();
        boolean hasPublic = publicKey != null && !publicKey.isBlank();
        try {
            if (!hasPrivate || !hasPublic) {
                log.warn("JWT_PRIVATE_KEY/JWT_PUBLIC_KEY not set - generating an EPHEMERAL RSA key pair. "
                        + "Do not run like this in production.");
                return generate();
            }
            KeyFactory kf = KeyFactory.getInstance("RSA");
            PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(pemBody(privateKey)));
            PublicKey pub = kf.generatePublic(new X509EncodedKeySpec(pemBody(publicKey)));
            return new KeyPair(pub, priv);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to load JWT RSA keys", e);
        }
    }

    public static KeyPair generate() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            return gen.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] pemBody(String value) {
        String pem = value.contains("-----BEGIN")
                ? value
                : new String(Base64.getDecoder().decode(value.trim()), StandardCharsets.UTF_8);
        String body = pem.replaceAll("-----(BEGIN|END)[^-]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
