import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Hashes passwords so our text files never hold a real password.
 *
 * <p>I used PBKDF2 with SHA-256, which is built into Java and is what OWASP and
 * RFC 8018 recommend for storing passwords. Each password gets its own random
 * 16-byte salt, so two people with the same password still get different hashes.
 * The hash is run 120,000 times on purpose, which makes guessing passwords slow
 * for an attacker. A saved hash looks like {@code pbkdf2$120000$salt$hash}.
 */
public final class PasswordUtil {
    private static final int ITERATIONS = 120000;

    // Private so nobody makes a PasswordUtil object. Everything here is static.
    private PasswordUtil() {
    }

    // Makes the hash we save when someone creates an account or changes their password.
    // The password must be 6 to 128 characters. Returns "pbkdf2$iterations$salt$hash".
    public static String hash(String password) {
        if (password == null || password.length() < 6 || password.length() > 128) {
            throw new IllegalArgumentException("Passwords must have 6 to 128 characters.");
        }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return "pbkdf2$" + ITERATIONS + "$" + Base64.getEncoder().encodeToString(salt)
                + "$" + Base64.getEncoder().encodeToString(derive(password, salt));
    }

    // Checks a login. It hashes the typed password with the saved salt and compares the results.
    // MessageDigest.isEqual takes the same time whether the first byte or the last byte is
    // wrong, so the timing doesn't give away how close a guess was.
    public static boolean matches(String password, String savedHash) {
        if (password == null || password.length() > 128 || !isValidHash(savedHash)) {
            return false;
        }
        String[] parts = savedHash.split("\\$");
        byte[] salt = Base64.getDecoder().decode(parts[2]);
        byte[] expected = Base64.getDecoder().decode(parts[3]);
        return MessageDigest.isEqual(expected, derive(password, salt));
    }

    // Checks that a saved hash has the right shape (4 parts, our iteration count, a 16-byte
    // salt, and a 32-byte hash). The file loader uses this to reject a broken user record.
    public static boolean isValidHash(String hash) {
        if (hash == null) {
            return false;
        }
        String[] parts = hash.split("\\$", -1);
        try {
            return parts.length == 4 && parts[0].equals("pbkdf2")
                    && parts[1].equals(String.valueOf(ITERATIONS))
                    && Base64.getDecoder().decode(parts[2]).length == 16
                    && Base64.getDecoder().decode(parts[3]).length == 32;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    // Does the actual PBKDF2 math with Java's built-in crypto library. Afterwards it wipes
    // the password characters from memory so they don't sit around.
    private static byte[] derive(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Password hashing is unavailable.", ex);
        } finally {
            spec.clearPassword();
        }
    }
}
