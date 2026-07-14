package src;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

public class WeatherDashboard {
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static void main(String[] args) {
        SwingUtilities.invokeLater(WeatherDashboard::createAndShowGui);
    }

    private static void createAndShowGui() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | UnsupportedLookAndFeelException ignored) {
        }

        UserManager userManager = new UserManager();
        FavoritesManager favoritesManager = new FavoritesManager();
        final String[] currentUser = new String[1];

        JFrame frame = new JFrame("Aplikasi Cuaca");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.getContentPane().setBackground(new Color(15, 30, 70));
        frame.setLayout(new BorderLayout(12, 12));

        JPanel rootPanel = new JPanel(new CardLayout());
        rootPanel.setOpaque(false);
        frame.add(rootPanel, BorderLayout.CENTER);

        JPanel loginPanel = new JPanel(new GridBagLayout());
        loginPanel.setOpaque(false);
        loginPanel.setBorder(new EmptyBorder(24, 24, 24, 24));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 10, 10, 10);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JLabel loginTitle = new JLabel("Login Weather Dashboard");
        loginTitle.setForeground(Color.WHITE);
        loginTitle.setFont(loginTitle.getFont().deriveFont(Font.BOLD, 28f));
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        loginPanel.add(loginTitle, gbc);

        JLabel loginSubtitle = new JLabel("Gunakan admin/admin untuk demo cepat.");
        loginSubtitle.setForeground(new Color(200, 220, 255));
        loginSubtitle.setFont(loginSubtitle.getFont().deriveFont(Font.PLAIN, 14f));
        gbc.gridy = 1;
        loginPanel.add(loginSubtitle, gbc);

        JLabel userLabel = new JLabel("Username:");
        userLabel.setForeground(Color.WHITE);
        userLabel.setFont(userLabel.getFont().deriveFont(Font.BOLD, 14f));
        JTextField usernameField = createTextField(18);
        JLabel passLabel = new JLabel("Password:");
        passLabel.setForeground(Color.WHITE);
        passLabel.setFont(passLabel.getFont().deriveFont(Font.BOLD, 14f));
        JPasswordField passwordField = new JPasswordField(18);
        passwordField.setFont(passwordField.getFont().deriveFont(14f));
        passwordField.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(120, 150, 255)), new EmptyBorder(6, 10, 6, 10)));
        passwordField.setBackground(new Color(12, 24, 45));
        passwordField.setForeground(Color.WHITE);
        passwordField.setOpaque(true);
        JButton loginButton = new JButton("Masuk");
        JButton registerButton = new JButton("Daftar");
        styleButton(loginButton);
        styleButton(registerButton);
        JLabel authStatus = createStatLabel("Masukkan username dan password.", 14, false, new Color(200, 220, 255));
        authStatus.setBorder(new EmptyBorder(10, 0, 0, 0));

        gbc.gridy = 2;
        gbc.gridwidth = 1;
        loginPanel.add(userLabel, gbc);
        gbc.gridx = 1;
        loginPanel.add(usernameField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 3;
        loginPanel.add(passLabel, gbc);
        gbc.gridx = 1;
        loginPanel.add(passwordField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 4;
        loginPanel.add(loginButton, gbc);
        gbc.gridx = 1;
        loginPanel.add(registerButton, gbc);
        gbc.gridx = 0;
        gbc.gridy = 5;
        gbc.gridwidth = 2;
        loginPanel.add(authStatus, gbc);

        JPanel dashboardPanel = new JPanel(new BorderLayout(16, 16));
        dashboardPanel.setOpaque(false);
        dashboardPanel.setBorder(new EmptyBorder(16, 16, 16, 16));

        JPanel navigationPanel = new JPanel(new BorderLayout());
        navigationPanel.setOpaque(false);
        JPanel navLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        navLeft.setOpaque(false);
        JLabel appLabel = new JLabel("Aplikasi Cuaca");
        appLabel.setForeground(Color.WHITE);
        appLabel.setFont(appLabel.getFont().deriveFont(Font.BOLD, 24f));
        navLeft.add(appLabel);
        JPanel navRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        navRight.setOpaque(false);
        navRight.add(createNavButton("Dashboard"));
        navRight.add(createNavButton("Favorit"));
        navRight.add(createNavButton("Laporan"));
        navRight.add(createNavButton("Profil"));
        navigationPanel.add(navLeft, BorderLayout.WEST);
        navigationPanel.add(navRight, BorderLayout.EAST);

        JPanel headerPanel = new JPanel(new BorderLayout(6, 6));
        headerPanel.setOpaque(false);
        JLabel titleLabel = new JLabel("Ringkasan Cuaca Saya");
        titleLabel.setForeground(Color.WHITE);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 28f));
        JLabel subtitleLabel = new JLabel("Pantau cuaca, kelola favorit, dan lihat status harian.");
        subtitleLabel.setForeground(new Color(190, 210, 255));
        subtitleLabel.setFont(subtitleLabel.getFont().deriveFont(Font.PLAIN, 14f));
        headerPanel.add(titleLabel, BorderLayout.NORTH);
        headerPanel.add(subtitleLabel, BorderLayout.SOUTH);

        JLabel welcomeLabel = new JLabel("");
        welcomeLabel.setForeground(new Color(210, 230, 255));
        welcomeLabel.setFont(welcomeLabel.getFont().deriveFont(Font.BOLD, 14f));
        JButton logoutButton = new JButton("Logout");
        styleButton(logoutButton);
        logoutButton.setPreferredSize(new Dimension(110, 34));

        JPanel headerCard = createCardPanel();
        headerCard.setLayout(new BorderLayout(10, 10));
        headerCard.add(headerPanel, BorderLayout.CENTER);
        JPanel headerSide = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        headerSide.setOpaque(false);
        headerSide.add(welcomeLabel);
        headerSide.add(logoutButton);
        headerCard.add(headerSide, BorderLayout.EAST);

        dashboardPanel.add(navigationPanel, BorderLayout.NORTH);
        dashboardPanel.add(headerCard, BorderLayout.CENTER);

        JPanel contentPanel = new JPanel(new BorderLayout(16, 16));
        contentPanel.setOpaque(false);

        JPanel searchCard = createCardPanel();
        JPanel searchActionPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        searchActionPanel.setOpaque(false);
        JLabel cityLabel = new JLabel("Cari kota:");
        cityLabel.setForeground(Color.WHITE);
        cityLabel.setFont(cityLabel.getFont().deriveFont(Font.BOLD, 14f));
        JTextField cityField = createTextField(24);
        JButton searchButton = new JButton("Cari");
        styleButton(searchButton);
        JButton addFavoriteButton = new JButton("Tambah Favorit");
        styleButton(addFavoriteButton);
        JButton removeFavoriteButton = new JButton("Hapus Favorit");
        styleButton(removeFavoriteButton);
        JButton loadFavoriteButton = new JButton("Muat Favorit");
        styleButton(loadFavoriteButton);
        searchActionPanel.add(cityLabel);
        searchActionPanel.add(cityField);
        searchActionPanel.add(searchButton);
        searchActionPanel.add(addFavoriteButton);
        searchActionPanel.add(removeFavoriteButton);
        searchActionPanel.add(loadFavoriteButton);
        searchCard.add(searchActionPanel, BorderLayout.CENTER);
        contentPanel.add(searchCard, BorderLayout.NORTH);

        JPanel mainPanel = new JPanel(new GridLayout(1, 2, 16, 16));
        mainPanel.setOpaque(false);

        JPanel infoPanel = new JPanel(new GridLayout(7, 2, 12, 12));
        infoPanel.setBackground(new Color(18, 40, 90));
        infoPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0, 115, 255), 1),
                new EmptyBorder(16, 16, 16, 16)));

        JLabel locationValue = createStatLabel("-", 16, true, Color.WHITE);
        JLabel temperatureValue = createStatLabel("-", 34, true, new Color(135, 220, 255));
        JLabel conditionValue = createStatLabel("-", 18, false, Color.WHITE);
        JLabel humidityValue = createStatLabel("-", 16, false, Color.WHITE);
        JLabel windValue = createStatLabel("-", 16, false, Color.WHITE);
        JLabel pressureValue = createStatLabel("-", 16, false, Color.WHITE);
        JLabel updatedValue = createStatLabel("-", 16, false, new Color(190, 220, 255));

        infoPanel.add(createStatLabel("Lokasi:", 14, true, new Color(180, 210, 255)));
        infoPanel.add(locationValue);
        infoPanel.add(createStatLabel("Suhu:", 14, true, new Color(180, 210, 255)));
        infoPanel.add(temperatureValue);
        infoPanel.add(createStatLabel("Kondisi:", 14, true, new Color(180, 210, 255)));
        infoPanel.add(conditionValue);
        infoPanel.add(createStatLabel("Kelembapan:", 14, true, new Color(180, 210, 255)));
        infoPanel.add(humidityValue);
        infoPanel.add(createStatLabel("Angin:", 14, true, new Color(180, 210, 255)));
        infoPanel.add(windValue);
        infoPanel.add(createStatLabel("Tekanan:", 14, true, new Color(180, 210, 255)));
        infoPanel.add(pressureValue);
        infoPanel.add(createStatLabel("Terakhir update:", 14, true, new Color(180, 210, 255)));
        infoPanel.add(updatedValue);

        ChartPanel chartPanel = new ChartPanel();
        chartPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0, 115, 255), 1),
                new EmptyBorder(10, 10, 10, 10)));
        chartPanel.setPreferredSize(new Dimension(680, 260));

        JTextArea logArea = new JTextArea(6, 1);
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setBackground(new Color(10, 22, 55));
        logArea.setForeground(new Color(200, 220, 255));
        logArea.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0, 115, 255), 1),
                new javax.swing.border.TitledBorder(null, "Log", 0, 0, logArea.getFont().deriveFont(Font.BOLD, 13f), new Color(180, 210, 255))));
        logScroll.setBackground(new Color(10, 22, 55));

        JPanel weatherCard = createCardPanel();
        weatherCard.add(infoPanel, BorderLayout.NORTH);
        weatherCard.add(chartPanel, BorderLayout.CENTER);
        weatherCard.add(logScroll, BorderLayout.SOUTH);

        DefaultListModel<String> favoritesModel = new DefaultListModel<>();
        JList<String> favoritesList = new JList<>(favoritesModel);
        favoritesList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        favoritesList.setBackground(new Color(23, 34, 58));
        favoritesList.setForeground(Color.WHITE);
        favoritesList.setSelectionBackground(new Color(65, 105, 225));
        JScrollPane favoritesScroll = new JScrollPane(favoritesList);
        favoritesScroll.setPreferredSize(new Dimension(220, 320));
        favoritesScroll.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0, 115, 255), 1),
                new EmptyBorder(10, 10, 10, 10)));

        JPanel favoritesCard = createCardPanel();
        favoritesCard.setLayout(new BorderLayout(12, 12));
        JLabel favoritesTitle = new JLabel("Daftar Favorit");
        favoritesTitle.setForeground(Color.WHITE);
        favoritesTitle.setFont(favoritesTitle.getFont().deriveFont(Font.BOLD, 18f));
        favoritesCard.add(favoritesTitle, BorderLayout.NORTH);
        favoritesCard.add(favoritesScroll, BorderLayout.CENTER);
        JPanel favoriteButtons = new JPanel(new GridLayout(3, 1, 10, 10));
        favoriteButtons.setOpaque(false);
        favoriteButtons.add(addFavoriteButton);
        favoriteButtons.add(removeFavoriteButton);
        favoriteButtons.add(loadFavoriteButton);
        favoritesCard.add(favoriteButtons, BorderLayout.SOUTH);

        JPanel sidePanel = new JPanel(new BorderLayout(16, 16));
        sidePanel.setOpaque(false);
        sidePanel.add(favoritesCard, BorderLayout.CENTER);

        mainPanel.add(weatherCard);
        mainPanel.add(sidePanel);
        contentPanel.add(mainPanel, BorderLayout.CENTER);

        dashboardPanel.add(contentPanel, BorderLayout.SOUTH);

        JLabel statusBar = new JLabel("Masuk untuk menggunakan dashboard.");
        statusBar.setOpaque(true);
        statusBar.setBackground(new Color(10, 18, 35));
        statusBar.setForeground(new Color(200, 220, 255));
        statusBar.setBorder(new EmptyBorder(10, 14, 10, 14));
        frame.add(statusBar, BorderLayout.SOUTH);

        rootPanel.add(loginPanel, "login");
        rootPanel.add(dashboardPanel, "dashboard");
        CardLayout cards = (CardLayout) rootPanel.getLayout();
        cards.show(rootPanel, "login");

        Action searchAction = new AbstractAction("Cari") {
            @Override
            public void actionPerformed(ActionEvent e) {
                String city = cityField.getText().trim();
                if (city.isEmpty()) {
                    updateStatus(statusBar, logArea, "Masukkan nama kota terlebih dahulu.");
                    return;
                }
                searchButton.setEnabled(false);
                updateStatus(statusBar, logArea, "Mencari kota dan mengambil data cuaca...");
                new WeatherWorker(city, locationValue, temperatureValue, conditionValue, humidityValue, windValue, pressureValue, updatedValue, chartPanel, statusBar, logArea, searchButton).execute();
            }
        };

        searchButton.addActionListener(searchAction);
        cityField.addActionListener(searchAction);

        addFavoriteButton.addActionListener(e -> {
            String user = currentUser[0];
            String city = cityField.getText().trim();
            if (user == null || user.isEmpty()) {
                updateStatus(statusBar, logArea, "Login diperlukan untuk menambahkan favorit.");
                return;
            }
            if (city.isEmpty()) {
                updateStatus(statusBar, logArea, "Masukkan nama kota untuk ditambahkan ke favorit.");
                return;
            }
            if (favoritesModel.contains(city)) {
                updateStatus(statusBar, logArea, "Kota sudah ada di favorit.");
                return;
            }
            favoritesModel.addElement(city);
            favoritesManager.saveFavorites(user, Collections.list(favoritesModel.elements()));
            updateStatus(statusBar, logArea, "Kota " + city + " ditambahkan ke favorit.");
        });

        removeFavoriteButton.addActionListener(e -> {
            String user = currentUser[0];
            String selected = favoritesList.getSelectedValue();
            if (user == null || user.isEmpty()) {
                updateStatus(statusBar, logArea, "Login diperlukan untuk menghapus favorit.");
                return;
            }
            if (selected == null) {
                updateStatus(statusBar, logArea, "Pilih favorit yang akan dihapus.");
                return;
            }
            favoritesModel.removeElement(selected);
            favoritesManager.saveFavorites(user, Collections.list(favoritesModel.elements()));
            updateStatus(statusBar, logArea, "Kota favorit " + selected + " dihapus.");
        });

        loadFavoriteButton.addActionListener(e -> {
            String selected = favoritesList.getSelectedValue();
            if (selected == null) {
                updateStatus(statusBar, logArea, "Pilih favorit untuk dimuat.");
                return;
            }
            cityField.setText(selected);
            searchButton.doClick();
        });

        loginButton.addActionListener(e -> {
            String username = usernameField.getText().trim();
            String password = new String(passwordField.getPassword()).trim();
            if (username.isEmpty() || password.isEmpty()) {
                authStatus.setText("Username dan password tidak boleh kosong.");
                return;
            }
            if (!userManager.authenticate(username, password)) {
                authStatus.setText("Login gagal. Periksa kembali username dan password.");
                return;
            }
            currentUser[0] = username;
            welcomeLabel.setText("Halo, " + username + "");
            populateFavoritesModel(favoritesModel, favoritesManager.loadFavorites(username));
            authStatus.setText("Login berhasil.");
            statusBar.setText("Sudah masuk sebagai " + username + ".");
            cards.show(rootPanel, "dashboard");
        });

        registerButton.addActionListener(e -> {
            String username = usernameField.getText().trim();
            String password = new String(passwordField.getPassword()).trim();
            if (username.isEmpty() || password.isEmpty()) {
                authStatus.setText("Username dan password diperlukan untuk mendaftar.");
                return;
            }
            if (userManager.userExists(username)) {
                authStatus.setText("Username sudah terdaftar.");
                return;
            }
            userManager.register(username, password);
            authStatus.setText("Akun terdaftar. Silakan login.");
        });

        logoutButton.addActionListener(e -> {
            currentUser[0] = null;
            usernameField.setText("");
            passwordField.setText("");
            authStatus.setText("Silakan login kembali.");
            cards.show(rootPanel, "login");
            updateStatus(statusBar, logArea, "Anda telah logout.");
        });

        frame.pack();
        frame.setMinimumSize(new Dimension(900, 720));
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private static JTextField createTextField(int columns) {
        JTextField field = new JTextField(columns);
        field.setFont(field.getFont().deriveFont(14f));
        field.setBackground(new Color(12, 24, 45));
        field.setForeground(Color.WHITE);
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(60, 100, 180)),
            new EmptyBorder(8, 12, 8, 12)));
        return field;
    }

    private static void styleButton(JButton button) {
        button.setPreferredSize(new Dimension(140, 36));
        button.setBackground(new Color(58, 123, 255));
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        button.setOpaque(true);
        button.setBorderPainted(false);
    }

    private static JButton createNavButton(String text) {
        JButton button = new JButton(text);
        button.setBackground(new Color(24, 40, 60));
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        return button;
    }

    private static JPanel createCardPanel() {
        JPanel card = new JPanel(new BorderLayout(10, 10));
        card.setOpaque(false);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(40, 65, 100), 1),
                new EmptyBorder(16, 16, 16, 16)));
        card.setBackground(new Color(16, 28, 50));
        card.setOpaque(true);
        return card;
    }

    private static void populateFavoritesModel(DefaultListModel<String> model, List<String> favorites) {
        model.clear();
        for (String favorite : favorites) {
            model.addElement(favorite);
        }
    }

    private static JLabel createStatLabel(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) size));
        return label;
    }

    private static void updateStatus(JLabel statusBar, JTextArea logArea, String message) {
        statusBar.setText(message);
        appendLog(logArea, message);
    }

    private static void appendLog(JTextArea logArea, String message) {
        String time = LocalDateTime.now().format(TIME_FORMAT);
        logArea.append(String.format("[%s] %s%n", time, message));
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private static class WeatherWorker extends SwingWorker<WeatherReport, Void> {
        private final String city;
        private final JLabel locationValue;
        private final JLabel temperatureValue;
        private final JLabel conditionValue;
        private final JLabel humidityValue;
        private final JLabel windValue;
        private final JLabel pressureValue;
        private final JLabel updatedValue;
        private final ChartPanel chartPanel;
        private final JLabel statusBar;
        private final JTextArea logArea;
        private final JButton searchButton;

        private WeatherWorker(
                String city,
                JLabel locationValue,
                JLabel temperatureValue,
                JLabel conditionValue,
                JLabel humidityValue,
                JLabel windValue,
                JLabel pressureValue,
                JLabel updatedValue,
                ChartPanel chartPanel,
                JLabel statusBar,
                JTextArea logArea,
                JButton searchButton) {
            this.city = city;
            this.locationValue = locationValue;
            this.temperatureValue = temperatureValue;
            this.conditionValue = conditionValue;
            this.humidityValue = humidityValue;
            this.windValue = windValue;
            this.pressureValue = pressureValue;
            this.updatedValue = updatedValue;
            this.chartPanel = chartPanel;
            this.statusBar = statusBar;
            this.logArea = logArea;
            this.searchButton = searchButton;
        }

        @Override
        protected WeatherReport doInBackground() throws Exception {
            GeocodeResult geo = geocodeCity(city);
            WeatherReport report = fetchWeather(geo);
            report.location = geo.niceName();
            return report;
        }

        @Override
        protected void done() {
            try {
                WeatherReport report = get();
                locationValue.setText(report.location);
                temperatureValue.setText(String.format("%.1f °C", report.temperature));
                conditionValue.setText(report.condition);
                humidityValue.setText(String.format("%.0f %%", report.humidity));
                windValue.setText(String.format("%.1f m/s", report.windSpeed));
                pressureValue.setText(String.format("%.0f hPa", report.pressure));
                updatedValue.setText(report.updateTime);
                chartPanel.setData(report.hourLabels, report.hourTemperatures);
                updateStatus(statusBar, logArea, "Data cuaca berhasil diperbarui.");
            } catch (InterruptedException | ExecutionException ex) {
                Throwable cause = ex.getCause();
                String message = (cause != null && cause.getMessage() != null) ? cause.getMessage() : ex.getMessage();
                updateStatus(statusBar, logArea, "Gagal mendapatkan data: " + message);
            } finally {
                searchButton.setEnabled(true);
            }
        }
    }

    private static GeocodeResult geocodeCity(String query) throws IOException, InterruptedException {
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        String url = "https://geocoding-api.open-meteo.com/v1/search?name=" + encoded + "&count=1&language=id";
        String json = fetchJson(url);
        String results = extractJsonArray(json, "results");
        if (results == null || results.isBlank()) {
            throw new IOException("Kota tidak ditemukan");
        }
        String first = extractFirstObject(results);
        if (first == null) {
            throw new IOException("Kota tidak ditemukan");
        }
        String name = extractJsonString(first, "name");
        String admin1 = extractJsonString(first, "admin1");
        String country = extractJsonString(first, "country");
        double latitude = extractJsonDouble(first, "latitude");
        double longitude = extractJsonDouble(first, "longitude");
        return new GeocodeResult(name, admin1, country, latitude, longitude);
    }

    private static WeatherReport fetchWeather(GeocodeResult geo) throws IOException, InterruptedException {
        String url = String.format(
                "https://api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s&current_weather=true&hourly=temperature_2m,relative_humidity_2m,wind_speed_10m,surface_pressure,weathercode&timezone=auto&forecast_days=1",
                URLEncoder.encode(String.valueOf(geo.latitude), StandardCharsets.UTF_8),
                URLEncoder.encode(String.valueOf(geo.longitude), StandardCharsets.UTF_8));
        String json = fetchJson(url);
        String currentWeather = extractJsonObject(json, "current_weather");
        if (currentWeather == null) {
            throw new IOException("Data cuaca tidak tersedia");
        }
        double temperature = extractJsonDouble(currentWeather, "temperature");
        double windSpeed = extractJsonDouble(currentWeather, "windspeed");
        double pressure = extractJsonDouble(currentWeather, "pressure");
        double humidity = extractJsonDouble(currentWeather, "relativehumidity");
        if (humidity == 0) {
            humidity = extractHourlyHumidity(json, currentWeather);
        }
        double weatherCode = extractJsonDouble(currentWeather, "weathercode");
        String time = extractJsonString(currentWeather, "time");

        String hourlyJson = extractJsonObject(json, "hourly");
        List<String> hourlyTimes = extractJsonStringArray(hourlyJson, "time");
        List<Double> hourlyTemperatures = extractJsonDoubleArray(hourlyJson, "temperature_2m");

        List<String> chartLabels = new ArrayList<>();
        List<Double> chartTemps = new ArrayList<>();
        int count = Math.min(7, Math.min(hourlyTimes.size(), hourlyTemperatures.size()));
        for (int i = Math.max(0, hourlyTimes.size() - count); i < hourlyTimes.size(); i++) {
            chartLabels.add(trimTime(hourlyTimes.get(i)));
            chartTemps.add(hourlyTemperatures.get(i));
        }

        return new WeatherReport(temperature, weatherDescription((int) weatherCode), windSpeed, pressure, humidity, time, chartLabels, chartTemps);
    }

    private static double extractHourlyHumidity(String json, String currentWeather) {
        String hourlyJson = extractJsonObject(json, "hourly");
        List<String> hourlyTimes = extractJsonStringArray(hourlyJson, "time");
        List<Double> hourlyHumidity = extractJsonDoubleArray(hourlyJson, "relative_humidity_2m");
        String currentTime = extractJsonString(currentWeather, "time");
        if (currentTime == null || hourlyTimes.isEmpty() || hourlyHumidity.isEmpty()) {
            return 0;
        }
        int nearest = nearestIndex(hourlyTimes, currentTime);
        if (nearest < 0 || nearest >= hourlyHumidity.size()) {
            return 0;
        }
        return hourlyHumidity.get(nearest);
    }

    private static int nearestIndex(List<String> times, String currentTime) {
        long currentMillis = parseTimeMillis(currentTime);
        int bestIndex = 0;
        long bestDiff = Long.MAX_VALUE;
        for (int i = 0; i < times.size(); i++) {
            long candidate = parseTimeMillis(times.get(i));
            long diff = Math.abs(candidate - currentMillis);
            if (diff < bestDiff) {
                bestDiff = diff;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private static long parseTimeMillis(String timeText) {
        if (timeText == null || timeText.length() < 19) return 0;
        String normalized = timeText.replace("T", " ");
        try {
            return java.time.LocalDateTime.parse(normalized, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (DateTimeParseException ex) {
            return 0;
        }
    }

    private static String fetchJson(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Permintaan gagal dengan kode " + response.statusCode());
        }
        return response.body();
    }

    private static String extractJsonArray(String json, String key) {
        int start = indexOfKey(json, key);
        if (start < 0) return null;
        start = json.indexOf('[', start);
        if (start < 0) return null;
        int end = findClosing(json, start, '[', ']');
        return end < 0 ? null : json.substring(start + 1, end);
    }

    private static String extractJsonObject(String json, String key) {
        int start = indexOfKey(json, key);
        if (start < 0) return null;
        start = json.indexOf('{', start);
        if (start < 0) return null;
        int end = findClosing(json, start, '{', '}');
        return end < 0 ? null : json.substring(start + 1, end);
    }

    private static String extractFirstObject(String arrayJson) {
        int start = arrayJson.indexOf('{');
        if (start < 0) return null;
        int end = findClosing(arrayJson, start, '{', '}');
        return end < 0 ? null : arrayJson.substring(start + 1, end);
    }

    private static String extractJsonString(String json, String key) {
        int idx = indexOfKey(json, key);
        if (idx < 0) return null;
        idx = json.indexOf(':', idx);
        if (idx < 0) return null;
        idx++;
        while (idx < json.length() && Character.isWhitespace(json.charAt(idx))) idx++;
        if (idx >= json.length() || json.charAt(idx) != '"') return null;
        idx++;
        StringBuilder sb = new StringBuilder();
        while (idx < json.length()) {
            char ch = json.charAt(idx);
            if (ch == '"') return sb.toString();
            if (ch == '\\' && idx + 1 < json.length()) {
                idx++;
                char next = json.charAt(idx);
                sb.append(switch (next) {
                    case '"' -> '"';
                    case '\\' -> '\\';
                    case '/' -> '/';
                    case 'b' -> '\b';
                    case 'f' -> '\f';
                    case 'n' -> '\n';
                    case 'r' -> '\r';
                    case 't' -> '\t';
                    default -> next;
                });
            } else {
                sb.append(ch);
            }
            idx++;
        }
        return null;
    }

    private static double extractJsonDouble(String json, String key) {
        int idx = indexOfKey(json, key);
        if (idx < 0) return 0;
        idx = json.indexOf(':', idx);
        if (idx < 0) return 0;
        idx++;
        while (idx < json.length() && Character.isWhitespace(json.charAt(idx))) idx++;
        int end = idx;
        while (end < json.length() && ",}]\n\r\t ".indexOf(json.charAt(end)) < 0) end++;
        String valueText = json.substring(idx, end).trim();
        try {
            return Double.parseDouble(valueText);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static List<String> extractJsonStringArray(String json, String key) {
        String array = extractJsonArray(json, key);
        List<String> values = new ArrayList<>();
        if (array == null || array.isBlank()) return values;
        int idx = 0;
        while (idx < array.length()) {
            while (idx < array.length() && Character.isWhitespace(array.charAt(idx))) idx++;
            if (idx >= array.length()) break;
            if (array.charAt(idx) != '"') {
                int nextComma = array.indexOf(',', idx);
                if (nextComma < 0) nextComma = array.length();
                values.add(array.substring(idx, nextComma).trim());
                idx = nextComma + 1;
                continue;
            }
            idx++;
            StringBuilder item = new StringBuilder();
            while (idx < array.length()) {
                char ch = array.charAt(idx);
                if (ch == '"') break;
                if (ch == '\\' && idx + 1 < array.length()) {
                    idx++;
                    item.append(array.charAt(idx));
                } else {
                    item.append(ch);
                }
                idx++;
            }
            values.add(item.toString());
            idx = array.indexOf(',', idx);
            if (idx < 0) break;
            idx++;
        }
        return values;
    }

    private static List<Double> extractJsonDoubleArray(String json, String key) {
        String array = extractJsonArray(json, key);
        List<Double> values = new ArrayList<>();
        if (array == null || array.isBlank()) return values;
        int start = 0;
        while (start < array.length()) {
            int end = array.indexOf(',', start);
            if (end < 0) end = array.length();
            String token = array.substring(start, end).trim();
            if (!token.isEmpty()) {
                try {
                    values.add(Double.parseDouble(token));
                } catch (NumberFormatException ignored) {
                }
            }
            start = end + 1;
        }
        return values;
    }

    private static int indexOfKey(String json, String key) {
        return json.indexOf('"' + key + '"');
    }

    private static int findClosing(String text, int start, char open, char close) {
        int depth = 0;
        for (int i = start; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == open) {
                depth++;
            } else if (ch == close) {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static String trimTime(String timeText) {
        if (timeText == null || timeText.length() < 16) return timeText;
        return timeText.substring(11, 16);
    }

    private static String weatherDescription(int code) {
        return switch (code) {
            case 0 -> "Cerah";
            case 1 -> "Hampir cerah";
            case 2 -> "Berawan";
            case 3 -> "Mendung";
            case 45, 48 -> "Kabut";
            case 51, 53, 55 -> "Gerimis";
            case 56, 57 -> "Hujan gerimis beku";
            case 61, 63, 65 -> "Hujan";
            case 66, 67 -> "Hujan beku";
            case 71, 73, 75 -> "Salju";
            case 77 -> "Es";
            case 80, 81, 82 -> "Hujan deras";
            case 85, 86 -> "Salju hujan";
            case 95, 96, 99 -> "Badai";
            default -> "Variatif";
        };
    }

    private static class GeocodeResult {
        private final String name;
        private final String admin1;
        private final String country;
        private final double latitude;
        private final double longitude;

        private GeocodeResult(String name, String admin1, String country, double latitude, double longitude) {
            this.name = name;
            this.admin1 = admin1;
            this.country = country;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        private String niceName() {
            StringBuilder builder = new StringBuilder(name);
            if (admin1 != null && !admin1.isBlank()) {
                builder.append(", ").append(admin1);
            }
            if (country != null && !country.isBlank()) {
                builder.append(", ").append(country);
            }
            return builder.toString();
        }
    }

    private static class WeatherReport {
        private final double temperature;
        private final String condition;
        private final double windSpeed;
        private final double pressure;
        private final double humidity;
        private final String updateTime;
        private final List<String> hourLabels;
        private final List<Double> hourTemperatures;
        private String location;

        private WeatherReport(double temperature, String condition, double windSpeed, double pressure, double humidity, String updateTime,
                              List<String> hourLabels, List<Double> hourTemperatures) {
            this.temperature = temperature;
            this.condition = condition;
            this.windSpeed = windSpeed;
            this.pressure = pressure;
            this.humidity = humidity;
            this.updateTime = updateTime;
            this.hourLabels = hourLabels;
            this.hourTemperatures = hourTemperatures;
        }
    }

    private static class UserManager {
        private static final Path USERS_FILE = Paths.get("users.txt");
        private final Map<String, String> users = new HashMap<>();

        private UserManager() {
            loadUsers();
            if (users.isEmpty()) {
                users.put("admin", "admin");
                saveUsers();
            }
        }

        private void loadUsers() {
            if (!Files.exists(USERS_FILE)) {
                return;
            }
            try (BufferedReader reader = new BufferedReader(new FileReader(USERS_FILE.toFile()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] parts = line.split(":", 2);
                    if (parts.length == 2) {
                        users.put(parts[0], parts[1]);
                    }
                }
            } catch (IOException ignored) {
            }
        }

        private void saveUsers() {
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(USERS_FILE.toFile()))) {
                for (Map.Entry<String, String> entry : users.entrySet()) {
                    writer.write(entry.getKey() + ":" + entry.getValue());
                    writer.newLine();
                }
            } catch (IOException ignored) {
            }
        }

        private boolean authenticate(String username, String password) {
            return users.containsKey(username) && users.get(username).equals(password);
        }

        private boolean userExists(String username) {
            return users.containsKey(username);
        }

        private void register(String username, String password) {
            users.put(username, password);
            saveUsers();
        }
    }

    private static class FavoritesManager {
        private static final Path FAVORITES_DIR = Paths.get("favorites");

        private FavoritesManager() {
            try {
                if (!Files.exists(FAVORITES_DIR)) {
                    Files.createDirectories(FAVORITES_DIR);
                }
            } catch (IOException ignored) {
            }
        }

        private List<String> loadFavorites(String username) {
            List<String> favorites = new ArrayList<>();
            if (username == null || username.isEmpty()) {
                return favorites;
            }
            Path favoritesFile = FAVORITES_DIR.resolve(username + ".txt");
            if (!Files.exists(favoritesFile)) {
                return favorites;
            }
            try (BufferedReader reader = new BufferedReader(new FileReader(favoritesFile.toFile()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) {
                        favorites.add(line.trim());
                    }
                }
            } catch (IOException ignored) {
            }
            return favorites;
        }

        private void saveFavorites(String username, List<String> favorites) {
            if (username == null || username.isEmpty()) {
                return;
            }
            Path favoritesFile = FAVORITES_DIR.resolve(username + ".txt");
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(favoritesFile.toFile()))) {
                for (String city : favorites) {
                    writer.write(city);
                    writer.newLine();
                }
            } catch (IOException ignored) {
            }
        }
    }

    private static class ChartPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        private transient List<String> labels = new ArrayList<>();
        private transient List<Double> values = new ArrayList<>();

        private void setData(List<String> labels, List<Double> values) {
            this.labels = new ArrayList<>(labels);
            this.values = new ArrayList<>(values);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            int width = getWidth();
            int height = getHeight();
            g2.setColor(Color.WHITE);
                // use dark background to match app theme
                g2.setColor(new Color(10, 22, 55));
                g2.fillRect(0, 0, width, height);
                g2.setColor(new Color(60, 90, 140));
                g2.drawRect(10, 10, width - 21, height - 21);

            if (values.isEmpty() || labels.isEmpty()) {
                g2.setColor(new Color(180, 200, 220));
                g2.drawString("Tidak ada data grafik", 20, 30);
                g2.dispose();
                return;
            }

            double minValue = values.stream().mapToDouble(Double::doubleValue).min().orElse(0);
            double maxValue = values.stream().mapToDouble(Double::doubleValue).max().orElse(0);
            if (minValue == maxValue) {
                minValue -= 1;
                maxValue += 1;
            }

            int left = 40;
            int right = width - 20;
            int top = 20;
            int bottom = height - 40;
            int count = values.size();
            int span = right - left;
            int stepX = count > 1 ? span / (count - 1) : 1;

            g2.setColor(new Color(220, 240, 255));
            g2.fillRect(left, top, right - left, bottom - top);

            g2.setColor(Color.LIGHT_GRAY);
            for (int i = 0; i <= 4; i++) {
                int y = top + ((bottom - top) * i / 4);
                g2.drawLine(left, y, right, y);
            }

            int previousX = 0;
            int previousY = 0;
            for (int i = 0; i < count; i++) {
                int x = left + i * stepX;
                int y = valueToY(values.get(i), minValue, maxValue, top, bottom);
                    g2.setColor(new Color(37, 99, 235));
                    g2.fillOval(x - 4, y - 4, 8, 8);
                if (i > 0) {
                    g2.drawLine(previousX, previousY, x, y);
                }
                previousX = x;
                previousY = y;
                    g2.setColor(new Color(220, 230, 240));
                    g2.drawString(labels.get(i), Math.max(4, x - 15), bottom + 20);
            }

            g2.setColor(new Color(220, 230, 240));
            g2.drawString(String.format("%.1f°C", maxValue), 12, top + 10);
            g2.drawString(String.format("%.1f°C", minValue), 12, bottom);
            g2.dispose();
        }

        private int valueToY(double value, double minValue, double maxValue, int top, int bottom) {
            double ratio = (value - minValue) / (maxValue - minValue);
            return bottom - (int) ((bottom - top) * ratio);
        }
    }
}
