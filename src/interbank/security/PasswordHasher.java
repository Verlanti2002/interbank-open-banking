
package interbank.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

// Provides password hashing and verification using PBKDF2
public final class PasswordHasher {

    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 256;
    private static final int ITERATIONS = 310000;

    private PasswordHasher() {
        // Utility class
    }

    public static String generateSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);

        return HexFormat.of().formatHex(salt);
    }

    public static int getIterations() {
        return ITERATIONS;
    }

    public static String hashPassword(
            String password,
            String salt,
            int iterations
    ) throws GeneralSecurityException {

        byte[] saltBytes = HexFormat.of().parseHex(salt);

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
            spec.clearPassword();
        }
    }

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

        return MessageDigest.isEqual(
                HexFormat.of().parseHex(calculatedHash),
                HexFormat.of().parseHex(expectedHash)
        );
    }
}
