package com.ec_2025_1.urna.utils;

import java.security.SecureRandom;
import java.util.Base64;

public class Security {
    public static String generateToken(int byteLength) {
        SecureRandom secureRandom = new SecureRandom();
        byte[] bytes = new byte[byteLength];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
