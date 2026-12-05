package ShYin.me.InfrasoundAuth;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;

public final class PasswordHasher {
    private static final SecureRandom RNG = new SecureRandom();

    public static String[] hash(String password) {
        try {
            byte[] salt = new byte[16];
            RNG.nextBytes(salt);
            byte[] hash = pbkdf2(password, salt);
            return new String[]{ Base64.getEncoder().encodeToString(hash),
                    Base64.getEncoder().encodeToString(salt) };
        } catch (Exception e) {
            throw new IllegalStateException("hashing failed", e);
        }
    }

    public static boolean verify(String password, String saltB64, String hashB64) {
        try {
            byte[] salt = Base64.getDecoder().decode(saltB64);
            byte[] expected = Base64.getDecoder().decode(hashB64);
            byte[] actual = pbkdf2(password, salt);
            return MessageDigest.isEqual(actual, expected);
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] pbkdf2(String password, byte[] salt) throws Exception {
        KeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120_000, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    }
}