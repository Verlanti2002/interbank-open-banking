
package interbank.security;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

import java.util.Arrays;
import java.util.Base64;

// Encrypts and decrypts bank access tokens using AES-GCM
public final class TokenEncryption {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int NONCE_LENGTH = 12;
    private static final int TAG_LENGTH = 128;

    private static final SecureRandom secureRandom = new SecureRandom();

    private TokenEncryption() {
        // Utility class
    }

    private static SecretKeySpec getSecretKey() {

        String encodedKey = System.getenv("INTERBANK_TOKEN_ENCRYPTION_KEY");

        if (encodedKey == null || encodedKey.isBlank()) {
            throw new IllegalStateException("Token encryption key is not configured.");
        }

        byte[] key = Base64.getDecoder().decode(encodedKey);

        if (key.length != 32) {
            throw new IllegalStateException("Token encryption key must contain 32 bytes.");
        }

        return new SecretKeySpec(key, "AES");
    }

    // Encrypts a token and returns its Base64 representation
    public static String encrypt(String token) throws GeneralSecurityException {

        byte[] nonce = new byte[NONCE_LENGTH];
        secureRandom.nextBytes(nonce);

        Cipher cipher = Cipher.getInstance(ALGORITHM);

        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(), new GCMParameterSpec(TAG_LENGTH, nonce));

        byte[] encrypted = cipher.doFinal(
                token.getBytes(StandardCharsets.UTF_8)
        );

        byte[] result = new byte[nonce.length + encrypted.length];

        System.arraycopy(nonce, 0, result, 0, nonce.length);
        System.arraycopy(encrypted, 0, result, nonce.length, encrypted.length);

        return Base64.getEncoder().encodeToString(result);
    }

    // Decrypts a previously encrypted token
    public static String decrypt(String encryptedToken) throws GeneralSecurityException {

        byte[] data = Base64.getDecoder().decode(encryptedToken);

        if (data.length <= NONCE_LENGTH) {
            throw new GeneralSecurityException("Invalid encrypted token.");
        }

        byte[] nonce = Arrays.copyOfRange(data, 0, NONCE_LENGTH);
        byte[] encrypted = Arrays.copyOfRange(data, NONCE_LENGTH, data.length);

        Cipher cipher = Cipher.getInstance(ALGORITHM);

        cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), new GCMParameterSpec(TAG_LENGTH, nonce));

        byte[] decrypted = cipher.doFinal(encrypted);

        return new String(decrypted, StandardCharsets.UTF_8);
    }
}
