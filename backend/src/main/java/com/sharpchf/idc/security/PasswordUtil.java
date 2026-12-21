package com.sharpchf.idc.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

public final class PasswordUtil {
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordUtil() {}

    public static String salt() {
        byte[] buf = new byte[16];
        RANDOM.nextBytes(buf);
        return HexFormat.of().formatHex(buf);
    }

    public static String hash(String salt, String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest((salt + ":" + password).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(dig);
        } catch (Exception ex) {
            throw new IllegalStateException("密码摘要失败", ex);
        }
    }

    public static boolean matches(String salt, String password, String expected) {
        return hash(salt, password).equalsIgnoreCase(expected);
    }
}
