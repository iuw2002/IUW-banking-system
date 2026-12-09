package com.bank;

import com.bank.service.BankService;
import com.bank.service.StorageService;
import com.bank.ui.BankSwingGUI;
import com.bank.ui.ConsoleUI;
import com.bank.web.WebServer;

import javax.swing.SwingUtilities;
import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.net.URI;

/**
 * Unified application entry point supporting Web Application, Desktop Swing GUI, and Console CLI.
 */
public class Main {
    private static final String DATA_FILE = "data/bank_data.txt";
    private static final String WEB_DIR = "web";
    private static final int DEFAULT_PORT = 8080;

    public static void main(String[] args) {
        StorageService storageService = new StorageService(DATA_FILE);
        BankService bankService = new BankService(storageService);

        boolean modeCli = false;
        boolean modeGui = false;
        boolean modeWeb = false;
        int webPort = DEFAULT_PORT;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--cli".equalsIgnoreCase(arg) || "-c".equalsIgnoreCase(arg)) {
                modeCli = true;
            } else if ("--gui".equalsIgnoreCase(arg) || "-g".equalsIgnoreCase(arg)) {
                modeGui = true;
            } else if ("--web".equalsIgnoreCase(arg) || "-w".equalsIgnoreCase(arg)) {
                modeWeb = true;
            } else if ("--port".equalsIgnoreCase(arg) && i + 1 < args.length) {
                try {
                    webPort = Integer.parseInt(args[++i]);
                } catch (NumberFormatException ignored) {}
            }
        }

        if (modeCli) {
            new ConsoleUI(bankService).start();
        } else if (modeGui) {
            launchGui(bankService);
        } else {
            // Default to Web Server Mode (or explicit --web)
            launchWebServer(bankService, webPort, true);
        }
    }

    public static void launchWebServer(BankService bankService, int port, boolean openBrowser) {
        try {
            WebServer webServer = new WebServer(bankService, port, WEB_DIR);
            webServer.start();

            String url = "http://localhost:" + port;
            System.out.println(">> Web Application available at: " + url);
            System.out.println(">> Press Ctrl+C in terminal to stop server.");

            if (openBrowser && !GraphicsEnvironment.isHeadless() && Desktop.isDesktopSupported()) {
                try {
                    Desktop.getDesktop().browse(new URI(url));
                } catch (Exception e) {
                    System.out.println("Note: Open " + url + " manually in your web browser.");
                }
            }

            // Keep alive
            Thread.currentThread().join();
        } catch (Exception e) {
            System.err.println("Error running web server: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void launchGui(BankService bankService) {
        SwingUtilities.invokeLater(() -> {
            try {
                BankSwingGUI gui = new BankSwingGUI(bankService);
                gui.setVisible(true);
            } catch (Exception e) {
                System.err.println("Failed to start GUI, falling back to CLI: " + e.getMessage());
                new ConsoleUI(bankService).start();
            }
        });
    }
}
