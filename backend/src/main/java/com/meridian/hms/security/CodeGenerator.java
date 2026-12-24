package com.meridian.hms.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Six-digit email codes. They are stored as an HMAC keyed with the server secret, because a plain hash
 * of six digits could be reversed instantly by anyone who obtained the database.
 */
@Component
public class CodeGenerator {

    private final SecureRandom random = new SecureRandom();
    private final byte[] key;

    public CodeGenerator(@Value("${app.jwt.secret}") String secret) {
        this.key = ("email-code:" + secret).getBytes(StandardCharsets.UTF_8);
    }

    public String next() {
        return String.format("%06d", random.nextInt(1_000_000));
    }

    /** The scope ties a code to one registration or account, so it is useless anywhere else. */
    public String hash(String scope, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((scope + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public boolean matches(String scope, String code, String expectedHash) {
        return code != null && MessageDigest.isEqual(
                hash(scope, code.strip()).getBytes(StandardCharsets.US_ASCII), expectedHash.getBytes(StandardCharsets.US_ASCII));
    }
}
