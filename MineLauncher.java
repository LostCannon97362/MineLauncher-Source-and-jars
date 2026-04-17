package com.minelauncher;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MineLauncher {
    private static final String CLIENT_ID = "YOUR_CLIENT_ID";
    private static final String DEVICE_CODE_URL = "https://login.microsoftonline.com/common/oauth2/v2.0/devicecode";
    private static final String TOKEN_URL = "https://login.microsoftonline.com/common/oauth2/v2.0/token";
    private static final String SCOPE = "XboxLive.signin offline_access openid profile";
    private static final File KEY_FILE = getAppFile("license-keys.csv");

    private final JFrame frame;
    private final JCheckBox javaCheckbox;
    private final JCheckBox bedrockCheckbox;
    private final JTextField licenseKeyField;
    private final JButton validateKeyButton;
    private final JButton continueButton;
    private final JButton playButton;
    private final JButton signInButton;
    private final JLabel statusLabel;
    private final KeyStore keyStore;
    private boolean signedIn;
    private boolean ownsGame;
    private boolean licenseValid;
    private String accessToken;

    public MineLauncher() {
        frame = new JFrame("MineLauncher Setup");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(500, 300);
        frame.setLocationRelativeTo(null);
        frame.setLayout(new BorderLayout(10, 10));

        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 10));
        JLabel header = new JLabel("<html><h2>Installation Step 2</h2><p>Sign in with Microsoft and choose Java, Bedrock, or both.</p></html>");
        headerPanel.add(header, BorderLayout.CENTER);
        frame.add(headerPanel, BorderLayout.NORTH);

        JPanel optionsPanel = new JPanel(new GridLayout(5, 1, 8, 8));
        optionsPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        signInButton = new JButton("Sign in with Microsoft");
        javaCheckbox = new JCheckBox("Java Edition");
        bedrockCheckbox = new JCheckBox("Bedrock Edition");
        licenseKeyField = new JTextField();
        validateKeyButton = new JButton("Validate Key");

        JPanel licensePanel = new JPanel(new BorderLayout(6, 6));
        licensePanel.add(new JLabel("License / Beta key:"), BorderLayout.WEST);
        licensePanel.add(licenseKeyField, BorderLayout.CENTER);
        licensePanel.add(validateKeyButton, BorderLayout.EAST);

        optionsPanel.add(signInButton);
        optionsPanel.add(javaCheckbox);
        optionsPanel.add(bedrockCheckbox);
        optionsPanel.add(licensePanel);
        frame.add(optionsPanel, BorderLayout.CENTER);

        signInButton.addActionListener(e -> startMicrosoftSignIn());
        javaCheckbox.addActionListener(e -> updateContinueState());
        bedrockCheckbox.addActionListener(e -> updateContinueState());
        licenseKeyField.addActionListener(e -> validateLicenseKey());
        validateKeyButton.addActionListener(e -> validateLicenseKey());
        keyStore = KeyStore.load(KEY_FILE);

        JPanel footerPanel = new JPanel(new BorderLayout(10, 10));
        footerPanel.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));
        statusLabel = new JLabel("You must sign in with Microsoft before continuing.");
        footerPanel.add(statusLabel, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        continueButton = new JButton("Continue");
        continueButton.setEnabled(false);
        continueButton.addActionListener(e -> onContinue());

        playButton = new JButton("Play");
        playButton.setEnabled(false);
        playButton.addActionListener(e -> onPlay());

        JButton exitButton = new JButton("Exit");
        exitButton.addActionListener(e -> System.exit(0));

        buttonPanel.add(exitButton);
        buttonPanel.add(continueButton);
        buttonPanel.add(playButton);
        footerPanel.add(buttonPanel, BorderLayout.SOUTH);
        frame.add(footerPanel, BorderLayout.SOUTH);

        frame.setVisible(true);
    }

    private void updateContinueState() {
        boolean selected = javaCheckbox.isSelected() || bedrockCheckbox.isSelected();
        continueButton.setEnabled(signedIn && selected && licenseValid);
        playButton.setEnabled(signedIn && selected && licenseValid);
        if (!signedIn) {
            statusLabel.setText("Sign in with Microsoft to enable Continue.");
        } else if (!licenseValid) {
            statusLabel.setText("Enter and validate a license or beta key to continue.");
        } else if (!selected) {
            statusLabel.setText("Select at least one edition to enable Continue.");
        } else if (!ownsGame) {
            statusLabel.setText("Signed in and license validated. Click Play to buy Minecraft if needed.");
        } else {
            statusLabel.setText("Signed in, license validated, and game owned. Ready to play.");
        }
    }

    private void startMicrosoftSignIn() {
        if (CLIENT_ID.equals("YOUR_CLIENT_ID")) {
            JOptionPane.showMessageDialog(frame,
                    "Please update MineLauncher.java with your Microsoft application client ID before signing in.",
                    "Client ID Required", JOptionPane.WARNING_MESSAGE);
            return;
        }

        signInButton.setEnabled(false);
        statusLabel.setText("Starting Microsoft sign-in...");

        new Thread(() -> {
            try {
                DeviceCodeResponse response = requestDeviceCode();
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame,
                        "Open the browser and sign in to Microsoft:\n" + response.verificationUri + "\n\nCode: " + response.userCode,
                        "Microsoft Sign-In", JOptionPane.INFORMATION_MESSAGE));
                pollForAccessToken(response.deviceCode, response.interval);
            } catch (Exception ex) {
                updateStatus("Microsoft sign-in failed: " + ex.getMessage());
                signInButton.setEnabled(true);
                signedIn = false;
                updateContinueState();
            }
        }).start();
    }

    private DeviceCodeResponse requestDeviceCode() throws IOException, InterruptedException {
        String body = "client_id=" + urlEncode(CLIENT_ID) + "&scope=" + urlEncode(SCOPE);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(DEVICE_CODE_URL))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Device code request failed: " + response.body());
        }

        return new DeviceCodeResponse(
                parseJsonField(response.body(), "device_code"),
                parseJsonField(response.body(), "user_code"),
                parseJsonField(response.body(), "verification_uri"),
                Integer.parseInt(parseJsonField(response.body(), "interval")));
    }

    private void pollForAccessToken(String deviceCode, int intervalSeconds) throws IOException, InterruptedException {
        long start = System.currentTimeMillis();
        while (true) {
            Thread.sleep(intervalSeconds * 1000L);

            String body = "grant_type=urn:ietf:params:oauth:grant-type:device_code"
                    + "&client_id=" + urlEncode(CLIENT_ID)
                    + "&device_code=" + urlEncode(deviceCode);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(TOKEN_URL))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .timeout(Duration.ofSeconds(30))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200 && response.body().contains("access_token")) {
                accessToken = parseJsonField(response.body(), "access_token");
                signedIn = true;
                SwingUtilities.invokeLater(() -> {
                    updateStatus("Microsoft sign-in complete.");
                    updateContinueState();
                    signInButton.setText("Signed in");
                    signInButton.setEnabled(false);
                });
                return;
            }

            String error = parseJsonField(response.body(), "error");
            if ("authorization_pending".equals(error)) {
                updateStatus("Waiting for Microsoft sign-in completion...");
                continue;
            }
            if ("authorization_declined".equals(error)) {
                throw new IOException("Sign-in was declined.");
            }
            if ("expired_token".equals(error)) {
                throw new IOException("The sign-in request has expired.");
            }
            if ("bad_verification_code".equals(error)) {
                throw new IOException("Bad verification code returned.");
            }

            throw new IOException("Token request failed: " + response.body());
        }
    }

    private void validateLicenseKey() {
        String key = licenseKeyField.getText().trim();
        if (key.isEmpty()) {
            licenseValid = false;
            updateStatus("License or beta key cannot be empty.");
            updateContinueState();
            return;
        }

        if (!key.matches("(?i)^(LICENSE|BETA)-[A-Z0-9]{4,}-[A-Z0-9]{4,}$")) {
            licenseValid = false;
            updateStatus("Invalid key format. Use LICENSE-XXXX-XXXX or BETA-XXXX-XXXX.");
            updateContinueState();
            return;
        }

        keyStore.reload();
        if (keyStore.isValidKey(key)) {
            boolean redeemed = keyStore.redeemKey(key);
            if (redeemed) {
                licenseValid = true;
                updateStatus("Key accepted and redeemed. You may continue.");
            } else {
                licenseValid = false;
                updateStatus("This key has already been redeemed.");
            }
        } else {
            licenseValid = false;
            updateStatus("Key not found or already redeemed.");
        }
        updateContinueState();
    }

    private void updateStatus(String text) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(text));
    }

    private static String parseJsonField(String json, String field) {
        Pattern pattern = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"([^\"]*)\"");
        Matcher matcher = pattern.matcher(json);
        if (matcher.find()) {
            return matcher.group(1);
        }
        pattern = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*([0-9]+)");
        matcher = pattern.matcher(json);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return "";
    }

    private static File getAppFile(String name) {
        try {
            File codeSource = new File(MineLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI().getPath());
            File dir = codeSource.isDirectory() ? codeSource : codeSource.getParentFile();
            return new File(dir, name);
        } catch (Exception e) {
            return new File(name);
        }
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private void onContinue() {
        if (!signedIn) {
            JOptionPane.showMessageDialog(frame,
                    "You must sign in with Microsoft before continuing.",
                    "Sign-In Required", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!licenseValid) {
            JOptionPane.showMessageDialog(frame,
                    "You must validate your license or beta key before continuing.",
                    "License Required", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String message;
        if (javaCheckbox.isSelected() && bedrockCheckbox.isSelected()) {
            message = "You selected both Java and Bedrock editions.";
        } else if (javaCheckbox.isSelected()) {
            message = "You selected Java edition.";
        } else {
            message = "You selected Bedrock edition.";
        }

        JOptionPane.showMessageDialog(frame, message, "Selection Confirmed", JOptionPane.INFORMATION_MESSAGE);
        updateContinueState();
    }

    private void onPlay() {
        if (!signedIn) {
            JOptionPane.showMessageDialog(frame,
                    "You must sign in with Microsoft before playing.",
                    "Sign-In Required", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!licenseValid) {
            JOptionPane.showMessageDialog(frame,
                    "You must validate your license or beta key before playing.",
                    "License Required", JOptionPane.WARNING_MESSAGE);
            return;
        }

        boolean selected = javaCheckbox.isSelected() || bedrockCheckbox.isSelected();
        if (!selected) {
            JOptionPane.showMessageDialog(frame,
                    "Select Java, Bedrock, or both before you can play.",
                    "Edition Required", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (!ownsGame) {
            int option = JOptionPane.showConfirmDialog(frame,
                    "It looks like you do not own Minecraft yet. Would you like to buy it now?",
                    "Purchase Required", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);
            if (option == JOptionPane.YES_OPTION) {
                openStorePage();
            }
            return;
        }

        JOptionPane.showMessageDialog(frame,
                "Launching Minecraft...",
                "Play", JOptionPane.INFORMATION_MESSAGE);
    }

    private void openStorePage() {
        try {
            URI storeUri = URI.create("https://www.minecraft.net/store/minecraft-java-edition");
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(storeUri);
            } else {
                JOptionPane.showMessageDialog(frame,
                        "Please open this link to purchase Minecraft:\n" + storeUri,
                        "Open Store", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(frame,
                    "Failed to open the store page. Please visit:\nhttps://www.minecraft.net/store/minecraft-java-edition",
                    "Open Store Failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(MineLauncher::new);
    }

    private static class DeviceCodeResponse {
        final String deviceCode;
        final String userCode;
        final String verificationUri;
        final int interval;

        DeviceCodeResponse(String deviceCode, String userCode, String verificationUri, int interval) {
            this.deviceCode = deviceCode;
            this.userCode = userCode;
            this.verificationUri = verificationUri;
            this.interval = interval;
        }
    }
}
