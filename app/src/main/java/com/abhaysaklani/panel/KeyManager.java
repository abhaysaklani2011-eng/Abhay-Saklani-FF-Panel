package com.abhaysaklani.panel;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.regex.Pattern;

public class KeyManager {

    private static final String PREF_FILE = "abhay_saklani_ff_vault";
    private static final String KEY_ACTIVE_TOKEN = "vip_active_token";
    private static final String KEY_AUTH_TIMESTAMP = "vip_auth_timestamp";
    private static final String INTERNAL_SALT = "ASP_FF_RMX3771_API34_SALT_9928";

    private static final Pattern KEY_FORMAT = Pattern.compile("^ASP-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}$");

    private final SharedPreferences securePrefs;

    public KeyManager(Context context) {
        SharedPreferences prefs;
        try {
            MasterKey masterKey = new MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();

            prefs = EncryptedSharedPreferences.create(
                    context,
                    PREF_FILE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
        } catch (Exception e) {
            prefs = context.getSharedPreferences(PREF_FILE + "_fallback", Context.MODE_PRIVATE);
        }
        this.securePrefs = prefs;
    }

    public ValidationResult validateAndSaveKey(String rawInput) {
        if (rawInput == null || rawInput.trim().isEmpty()) {
            return new ValidationResult(false, "Key field cannot be empty.");
        }

        String normalized = rawInput.trim().toUpperCase(Locale.US);

        if (!KEY_FORMAT.matcher(normalized).matches()) {
            return new ValidationResult(false, "Invalid format. Required: ASP-XXXX-XXXX-XXXX");
        }

        String[] parts = normalized.split("-");
        String payload = parts[1] + parts[2];
        String providedChecksum = parts[3];
        String expectedChecksum = computeChecksum(payload);

        if (!providedChecksum.equals(expectedChecksum)) {
            return new ValidationResult(false, "Key checksum verification failed.");
        }

        securePrefs.edit()
                .putString(KEY_ACTIVE_TOKEN, normalized)
                .putLong(KEY_AUTH_TIMESTAMP, System.currentTimeMillis())
                .apply();

        return new ValidationResult(true, "VIP License verified & bound to device.");
    }

    public String generateDemoKeyForUser() {
        String block1 = "FF01";
        String block2 = "3771";
        String checksum = computeChecksum(block1 + block2);
        return "ASP-" + block1 + "-" + block2 + "-" + checksum;
    }

    private String computeChecksum(String payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((payload + INTERNAL_SALT).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 2; i++) {
                String h = Integer.toHexString(0xff & hash[i]);
                if (h.length() == 1) hex.append('0');
                hex.append(h);
            }
            return hex.toString().toUpperCase(Locale.US);
        } catch (NoSuchAlgorithmException e) {
            return "0000";
        }
    }

    public boolean isAuthenticated() {
        String savedKey = securePrefs.getString(KEY_ACTIVE_TOKEN, null);
        if (savedKey == null || !KEY_FORMAT.matcher(savedKey).matches()) {
            return false;
        }
        String[] parts = savedKey.split("-");
        return parts[3].equals(computeChecksum(parts[1] + parts[2]));
    }

    public String getSavedKeyMasked() {
        String key = securePrefs.getString(KEY_ACTIVE_TOKEN, "");
        if (key.length() == 18) {
            return "ASP-****-****-" + key.substring(14);
        }
        return "NONE";
    }

    public void logoutAndReset() {
        securePrefs.edit().clear().apply();
    }

    public static class ValidationResult {
        public final boolean isValid;
        public final String message;

        public ValidationResult(boolean isValid, String message) {
            this.isValid = isValid;
            this.message = message;
        }
    }
}
