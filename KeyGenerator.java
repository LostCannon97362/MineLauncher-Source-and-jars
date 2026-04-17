package com.minelauncher;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;

public class KeyGenerator extends JFrame {
    private static final File KEY_FILE = getAppFile("license-keys.csv");

    private final KeyStore keyStore;
    private final JTextArea keyListArea;
    private final JRadioButton licenseButton;
    private final JRadioButton betaButton;
    private final JButton generateButton;
    private final JLabel statusLabel;

    public KeyGenerator() {
        super("MineLauncher Key Generator");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(620, 420);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));

        keyStore = KeyStore.load(KEY_FILE);

        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        licenseButton = new JRadioButton("License Key", true);
        betaButton = new JRadioButton("Beta Key");
        ButtonGroup group = new ButtonGroup();
        group.add(licenseButton);
        group.add(betaButton);
        generateButton = new JButton("Generate Key");
        statusLabel = new JLabel("Ready to generate keys.");

        topPanel.add(licenseButton);
        topPanel.add(betaButton);
        topPanel.add(generateButton);
        topPanel.add(statusLabel);
        add(topPanel, BorderLayout.NORTH);

        keyListArea = new JTextArea();
        keyListArea.setEditable(false);
        keyListArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        add(new JScrollPane(keyListArea), BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        JButton refreshButton = new JButton("Refresh List");
        bottomPanel.add(refreshButton);
        add(bottomPanel, BorderLayout.SOUTH);

        generateButton.addActionListener(e -> generateKey());
        refreshButton.addActionListener(e -> refreshKeyList());

        refreshKeyList();
        setVisible(true);
    }

    private void generateKey() {
        String type = licenseButton.isSelected() ? "LICENSE" : "BETA";
        String key = keyStore.generateKey(type);
        statusLabel.setText("Generated " + type + " key: " + key);
        refreshKeyList();
    }

    private void refreshKeyList() {
        List<String> lines = keyStore.getAllKeys();
        StringBuilder builder = new StringBuilder();
        for (String line : lines) {
            builder.append(line).append("\n");
        }
        keyListArea.setText(builder.toString());
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(KeyGenerator::new);
    }

    private static File getAppFile(String name) {
        try {
            File codeSource = new File(KeyGenerator.class.getProtectionDomain().getCodeSource().getLocation().toURI().getPath());
            File dir = codeSource.isDirectory() ? codeSource : codeSource.getParentFile();
            return new File(dir, name);
        } catch (Exception e) {
            return new File(name);
        }
    }
}
