package interbank.security;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Utility class for authenticated symmetric encryption and decryption of bank
 * access tokens using AES-256 in Galois/Counter Mode (AES-GCM).
 * <p>
 * Each encrypted value bundles a fresh 12-byte random nonce followed by the
 * ciphertext and 128-bit authentication tag, encoded as a single Base64 string.
 */
public final class TokenEncryption {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int NONCE_LENGTH = 12;
    private static final int TAG_LENGTH = 128;

    private static final SecureRandom secureRandom = new SecureRandom();

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private TokenEncryption() {
        // Utility class
    }

    /**
     * Loads and validates the 256-bit (32-byte) AES key from the
     * {@code INTERBANK_TOKEN_ENCRYPTION_KEY} environment variable.
     *
     * @return the {@link SecretKeySpec} used to initialize AES-GCM
     * @throws IllegalStateException if the environment variable is missing or not 32 bytes long
     */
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

    /**
     * Encrypts a plain-text bank access token with AES-256-GCM using a fresh random nonce.
     *
     * @param token the plain-text access token to protect
     * @return a Base64 string containing {@code [12-byte nonce || ciphertext + GCM tag]}
     * @throws GeneralSecurityException if encryption fails
     */
    public static String encrypt(String token) throws GeneralSecurityException {

        // Generate a unique 12-byte nonce (IV) for every single encryption
        byte[] nonce = new byte[NONCE_LENGTH];
        secureRandom.nextBytes(nonce);

        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(), new GCMParameterSpec(TAG_LENGTH, nonce));

        byte[] encrypted = cipher.doFinal(
                token.getBytes(StandardCharsets.UTF_8)
        );

        // Prepend the nonce to the ciphertext so decrypt() can extract it later
        byte[] result = new byte[nonce.length + encrypted.length];
        System.arraycopy(nonce, 0, result, 0, nonce.length);
        System.arraycopy(encrypted, 0, result, nonce.length, encrypted.length);

        return Base64.getEncoder().encodeToString(result);
    }

    /**
     * Decrypts and verifies the integrity of a Base64-encoded AES-GCM token.
     *
     * @param encryptedToken the Base64 string produced by {@link #encrypt(String)}
     * @return the original plain-text access token
     * @throws GeneralSecurityException if decryption or GCM authentication tag verification fails
     */
    public static String decrypt(String encryptedToken) throws GeneralSecurityException {

        byte[] data = Base64.getDecoder().decode(encryptedToken);

        if (data.length <= NONCE_LENGTH) {
            throw new GeneralSecurityException("Invalid encrypted token.");
        }

        // Split the payload back into the 12-byte nonce and the ciphertext+tag
        byte[] nonce = Arrays.copyOfRange(data, 0, NONCE_LENGTH);
        byte[] encrypted = Arrays.copyOfRange(data, NONCE_LENGTH, data.length);

        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), new GCMParameterSpec(TAG_LENGTH, nonce));

        byte[] decrypted = cipher.doFinal(encrypted);

        return new String(decrypted, StandardCharsets.UTF_8);
    }
}