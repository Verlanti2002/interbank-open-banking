package interbank.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Utility class for secure password hashing and verification using
 * PBKDF2 with HMAC-SHA256.
 * <p>
 * Uses a 128-bit random salt, 256-bit derived key output, and 310,000 iterations
 * (aligned with OWASP recommendations) to protect stored credentials against
 * brute-force and rainbow-table attacks.
 */
public final class PasswordHasher {

    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 256;
    private static final int ITERATIONS = 310000;

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private PasswordHasher() {
        // Utility class
    }

    /**
     * Generates a cryptographically strong random 16-byte salt encoded as a
     * 32-character hexadecimal string.
     *
     * @return a random hex-encoded salt
     */
    public static String generateSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);

        return HexFormat.of().formatHex(salt);
    }

    /**
     * Returns the default PBKDF2 iteration count configured for new passwords.
     *
     * @return the number of hashing iterations
     */
    public static int getIterations() {
        return ITERATIONS;
    }

    /**
     * Derives a 256-bit hexadecimal password hash from a plain-text password,
     * a hex-encoded salt, and an iteration count.
     *
     * @param password   the plain-text password to hash
     * @param salt       the hex-encoded random salt
     * @param iterations the number of PBKDF2 iterations
     * @return the derived hash as a lowercase hexadecimal string
     * @throws GeneralSecurityException if the PBKDF2 algorithm is unavailable or invalid
     */
    public static String hashPassword(
            String password,
            String salt,
            int iterations
    ) throws GeneralSecurityException {

        byte[] saltBytes = HexFormat.of().parseHex(salt);

        // Build key specification with password characters, salt, iterations, and output bit length
        PBEKeySpec spec = new PBEKeySpec(
                password.toCharArray(),
                saltBytes,
                iterations,
                HASH_LENGTH
        );

        try {
            SecretKeyFactory factory =
                    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");

            byte[] hash = factory.generateSecret(spec).getEncoded();

            return HexFormat.of().formatHex(hash);

        } finally {
            // Erase the plain-text password characters from memory immediately after hashing
            spec.clearPassword();
        }
    }

    /**
     * Verifies a candidate plain-text password against a stored salt and expected hash
     * using a constant-time comparison to prevent timing attacks.
     *
     * @param password     the plain-text password provided during login
     * @param salt         the hex-encoded salt stored for the user
     * @param expectedHash the expected hex-encoded hash stored in the database
     * @param iterations   the iteration count used when the password was originally hashed
     * @return {@code true} if the password matches, {@code false} otherwise
     * @throws GeneralSecurityException if hashing fails
     */
    public static boolean verifyPassword(
            String password,
            String salt,
            String expectedHash,
            int iterations
    ) throws GeneralSecurityException {

        String calculatedHash = hashPassword(
                password,
                salt,
                iterations
        );

        // Constant-time byte comparison prevents attackers from guessing the hash byte-by-byte
        return MessageDigest.isEqual(
                HexFormat.of().parseHex(calculatedHash),
                HexFormat.of().parseHex(expectedHash)
        );
    }
}