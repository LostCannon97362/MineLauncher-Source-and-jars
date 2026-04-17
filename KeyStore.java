package com.minelauncher;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class KeyStore {
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final char[] KEY_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();
    private static final Random RANDOM = new Random();

    private final File storageFile;
    private final Map<String, KeyRecord> keys;

    private KeyStore(File storageFile, Map<String, KeyRecord> keys) {
        this.storageFile = storageFile;
        this.keys = keys;
    }

    public static KeyStore load(File storageFile) {
        Map<String, KeyRecord> keys = new LinkedHashMap<>();
        if (!storageFile.exists()) {
            return new KeyStore(storageFile, keys);
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(storageFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", -1);
                if (parts.length >= 5) {
                    String key = parts[0];
                    String type = parts[1];
                    boolean redeemed = Boolean.parseBoolean(parts[2]);
                    String createdAt = parts[3];
                    String redeemedAt = parts[4];
                    keys.put(key, new KeyRecord(key, type, redeemed, createdAt, redeemedAt));
                }
            }
        } catch (IOException ignored) {
            // If the file cannot be read, start with an empty store.
        }

        return new KeyStore(storageFile, keys);
    }

    public synchronized void reload() {
        Map<String, KeyRecord> loadedKeys = new LinkedHashMap<>();
        if (!storageFile.exists()) {
            keys.clear();
            return;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(storageFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(",", -1);
                if (parts.length >= 5) {
                    String key = parts[0];
                    String type = parts[1];
                    boolean redeemed = Boolean.parseBoolean(parts[2]);
                    String createdAt = parts[3];
                    String redeemedAt = parts[4];
                    loadedKeys.put(key, new KeyRecord(key, type, redeemed, createdAt, redeemedAt));
                }
            }
        } catch (IOException ignored) {
            // If the file cannot be read, keep the current loaded keys.
        }

        keys.clear();
        keys.putAll(loadedKeys);
    }

    public synchronized String generateKey(String keyType) {
        String prefix = keyType.equalsIgnoreCase("BETA") ? "BETA" : "LICENSE";
        String key = prefix + "-" + randomSegment() + "-" + randomSegment();
        keys.put(key, new KeyRecord(key, prefix, false, LocalDateTime.now().format(FORMATTER), ""));
        save();
        return key;
    }

    public synchronized boolean redeemKey(String key) {
        KeyRecord record = keys.get(key);
        if (record == null || record.redeemed) {
            return false;
        }
        record.redeemed = true;
        record.redeemedAt = LocalDateTime.now().format(FORMATTER);
        save();
        return true;
    }

    public synchronized boolean isValidKey(String key) {
        KeyRecord record = keys.get(key);
        return record != null && !record.redeemed;
    }

    public synchronized List<String> getAllKeys() {
        List<String> list = new ArrayList<>();
        for (KeyRecord record : keys.values()) {
            list.add(record.toDisplayString());
        }
        return list;
    }

    private String randomSegment() {
        StringBuilder segment = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            segment.append(KEY_CHARS[RANDOM.nextInt(KEY_CHARS.length)]);
        }
        return segment.toString();
    }

    private void save() {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(storageFile, false))) {
            for (KeyRecord record : keys.values()) {
                writer.write(record.toCsvLine());
                writer.newLine();
            }
        } catch (IOException ignored) {
            // Failing to save should not crash the app.
        }
    }

    private static class KeyRecord {
        final String key;
        final String type;
        boolean redeemed;
        final String createdAt;
        String redeemedAt;

        KeyRecord(String key, String type, boolean redeemed, String createdAt, String redeemedAt) {
            this.key = key;
            this.type = type;
            this.redeemed = redeemed;
            this.createdAt = createdAt;
            this.redeemedAt = redeemedAt;
        }

        String toCsvLine() {
            return String.join(",", key, type, Boolean.toString(redeemed), createdAt, redeemedAt == null ? "" : redeemedAt);
        }

        String toDisplayString() {
            return key + " [" + type + "] " + (redeemed ? "REDEEMED" : "VALID");
        }
    }
}
