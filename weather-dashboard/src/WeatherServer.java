package src;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

public class WeatherServer {
    private static final int PORT = 8000;
    private static final Path ROOT = Paths.get(".").toAbsolutePath().normalize();
    private static final Path FAVORITES_FILE = ROOT.resolve("favorites.db");
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static void main(String[] args) throws IOException {
        if (!Files.exists(FAVORITES_FILE)) {
            Files.createFile(FAVORITES_FILE);
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", new PageHandler());
        server.createContext("/search", new PageHandler());
        server.createContext("/favorites", new FavoritePageHandler());
        server.createContext("/api/favorites", new FavoritesHandler());
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        System.out.println("WeatherServer berjalan di http://localhost:" + PORT);
    }

    private static class PageHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            setCorsHeaders(exchange);
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendMethodNotAllowed(exchange);
                return;
            }

            String query = exchange.getRequestURI().getQuery();
            Map<String, String> params = parseQuery(query);
            String city = params.getOrDefault("city", "").trim();
            String message = "";
            WeatherData weather = null;

            if (!city.isBlank()) {
                try {
                    GeocodeResult geo = geocodeCity(city);
                    weather = fetchWeather(geo);
                    weather.location = geo.niceName();
                } catch (Exception ex) {
                    message = ex.getMessage() == null ? "Tidak dapat mengambil data cuaca." : ex.getMessage();
                }
            }

            List<Favorite> favorites = loadFavorites();
            String html = renderPage(city, weather, message, favorites);
            sendHtml(exchange, html);
        }
    }

    private static class FavoritePageHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            setCorsHeaders(exchange);
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                Map<String, String> form = parseForm(exchange);
                String city = form.getOrDefault("city", "").trim();
                String label = form.getOrDefault("label", city).trim();
                if (city.isBlank()) {
                    sendHtml(exchange, renderPage("", null, "Nama kota wajib diisi sebelum menambahkan favorit.", loadFavorites()));
                    return;
                }

                try {
                    GeocodeResult geo = geocodeCity(city);
                    WeatherData weather = fetchWeather(geo);
                    weather.location = geo.niceName();
                    List<Favorite> favorites = loadFavorites();
                    Favorite favorite = new Favorite(String.valueOf(System.currentTimeMillis()), label, geo.name, String.valueOf(geo.latitude), String.valueOf(geo.longitude), geo.timezone);
                    if (favorites.stream().noneMatch(item -> item.key().equals(favorite.key()))) {
                        favorites.add(favorite);
                        saveFavorites(favorites);
                    }
                    String html = renderPage(city, weather, "Favorit berhasil disimpan.", favorites);
                    sendHtml(exchange, html);
                } catch (Exception ex) {
                    String html = renderPage(city, null, ex.getMessage() == null ? "Gagal menyimpan favorit." : ex.getMessage(), loadFavorites());
                    sendHtml(exchange, html);
                }
                return;
            }

            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                String html = renderPage("", null, "", loadFavorites());
                sendHtml(exchange, html);
                return;
            }

            sendMethodNotAllowed(exchange);
        }
    }

    private static class FavoritesHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            setCorsHeaders(exchange);
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            try {
                if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                    List<Favorite> favorites = loadFavorites();
                    sendJson(exchange, 200, favoritesToJson(favorites));
                } else if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                    Map<String, String> form = parseForm(exchange);
                    String action = form.getOrDefault("action", "list");
                    List<Favorite> favorites = loadFavorites();
                    if ("add".equalsIgnoreCase(action)) {
                        Favorite favorite = Favorite.fromForm(form);
                        if (favorite == null) {
                            sendError(exchange, 400, "Data favorit tidak valid.");
                            return;
                        }
                        if (favorites.stream().anyMatch(item -> item.key().equals(favorite.key()))) {
                            sendError(exchange, 409, "Favorit sudah ada.");
                            return;
                        }
                        favorites.add(favorite);
                        saveFavorites(favorites);
                        sendJson(exchange, 201, favorite.toJson());
                        return;
                    }
                    sendJson(exchange, 200, favoritesToJson(favorites));
                } else {
                    sendMethodNotAllowed(exchange);
                }
            } catch (IOException ex) {
                sendError(exchange, 500, "Kesalahan server: " + ex.getMessage());
            }
        }
    }

    private static void setCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> result = new HashMap<>();
        if (query == null || query.isBlank()) {
            return result;
        }
        for (String part : query.split("&")) {
            int idx = part.indexOf('=');
            if (idx < 0) {
                continue;
            }
            String name = decode(part.substring(0, idx));
            String value = decode(part.substring(idx + 1));
            result.put(name, value);
        }
        return result;
    }

    private static Map<String, String> parseForm(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        Map<String, String> result = new HashMap<>();
        if (body == null || body.isBlank()) {
            return result;
        }
        for (String part : body.split("&")) {
            int idx = part.indexOf('=');
            if (idx < 0) {
                continue;
            }
            String name = decode(part.substring(0, idx));
            String value = decode(part.substring(idx + 1));
            result.put(name, value);
        }
        return result;
    }

    private static String readRequestBody(HttpExchange exchange) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        }
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static void sendHtml(HttpExchange exchange, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        String body = "{\"error\":\"" + escapeJson(message) + "\"}";
        sendJson(exchange, status, body);
    }

    private static void sendMethodNotAllowed(HttpExchange exchange) throws IOException {
        sendError(exchange, 405, "Metode tidak diizinkan");
    }

    private static String renderPage(String city, WeatherData weather, String message, List<Favorite> favorites) {
        StringBuilder html = new StringBuilder();
        html.append("<!doctype html>");
        html.append("<html lang=\"id\">");
        html.append("<head><meta charset=\"utf-8\" /><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\" />");
        html.append("<title>Aplikasi Cuaca</title>");
        html.append("<style>");
        html.append("body{font-family:Inter,Segoe UI,sans-serif;margin:0;background:linear-gradient(135deg,#07111f,#12335d);color:#eaf2ff;}" );
        html.append("main{max-width:1040px;margin:0 auto;padding:32px 20px 48px;}" );
        html.append(".card{background:rgba(5,15,32,0.84);border:1px solid rgba(148,163,184,0.2);border-radius:24px;padding:24px;box-shadow:0 18px 60px rgba(2,8,23,0.35);}" );
        html.append(".grid{display:grid;gap:18px;}" );
        html.append("form{display:flex;flex-wrap:wrap;gap:12px;align-items:center;margin-top:12px;}" );
        html.append("input,button{padding:12px 14px;border-radius:12px;border:1px solid #4b6c9d;font-size:1rem;}" );
        html.append("button{background:#3b82f6;color:white;border:none;cursor:pointer;font-weight:600;}" );
        html.append("button.secondary{background:#0f172a;border:1px solid #3b82f6;}" );
        html.append(".muted{color:#94a3b8;}" );
        html.append(".metrics{display:grid;grid-template-columns:repeat(auto-fit,minmax(160px,1fr));gap:12px;margin-top:14px;}" );
        html.append(".metric{background:rgba(15,23,42,0.7);padding:12px;border-radius:14px;border:1px solid rgba(96,165,250,0.24);}" );
        html.append("ul{padding-left:18px;}" );
        html.append("li{margin-bottom:8px;}" );
        html.append("</style></head><body><main>");
        html.append("<section class=\"card\"><h1>Aplikasi Cuaca</h1>");
        html.append("<form method=\"get\" action=\"/search\"><input name=\"city\" value=\"" ).append(escapeHtml(city)).append("\" placeholder=\"Masukkan nama kota\" style=\"min-width:280px;\" /><button type=\"submit\">Cari cuaca</button></form>");
        html.append("<form method=\"post\" action=\"/favorites\"><input name=\"city\" value=\"" ).append(escapeHtml(city)).append("\" placeholder=\"Kota untuk favorit\" style=\"min-width:280px;\" /><input name=\"label\" placeholder=\"Label favorit\" /><button class=\"secondary\" type=\"submit\">Tambah favorit</button></form>");
        if (!message.isBlank()) {
            html.append("<p style=\"margin-top:14px;color:#fcd34d;\">" ).append(escapeHtml(message)).append("</p>");
        }
        if (weather != null) {
            html.append("<div class=\"grid\" style=\"margin-top:20px;\">");
            html.append("<div class=\"card\"><h2>").append(escapeHtml(weather.location)).append("</h2>");
            html.append("<p style=\"font-size:1.4rem;font-weight:700;margin:6px 0;\">" ).append(String.format("%.1f°C", weather.temperature)).append("</p>");
            html.append("<p class=\"muted\">" ).append(escapeHtml(weather.condition)).append("</p>");
            html.append("<div class=\"metrics\">");
            html.append("<div class=\"metric\"><strong>Angin</strong><div>").append(String.format("%.1f m/s", weather.windSpeed)).append("</div></div>");
            html.append("<div class=\"metric\"><strong>Kelembapan</strong><div>").append(String.format("%.0f %%", weather.humidity)).append("</div></div>");
            html.append("<div class=\"metric\"><strong>Tekanan</strong><div>").append(String.format("%.0f hPa", weather.pressure)).append("</div></div>");
            html.append("<div class=\"metric\"><strong>Update</strong><div>").append(escapeHtml(weather.updateTime)).append("</div></div>");
            html.append("</div></div>");
            html.append("<div class=\"card\"><h3>Prakiraan 7 jam</h3><ul>");
            for (int i = 0; i < weather.hourLabels.size(); i++) {
                html.append("<li>").append(escapeHtml(weather.hourLabels.get(i))).append(" : ").append(String.format("%.1f°C", weather.hourTemperatures.get(i))).append("</li>");
            }
            html.append("</ul></div>");
            html.append("</div>");
        }

        html.append("<div class=\"card\" style=\"margin-top:18px;\"><h3>Favorit</h3>");
        if (favorites.isEmpty()) {
            html.append("<p class=\"muted\">Belum ada favorit. Tambahkan kota dari pencaharian di atas.</p>");
        } else {
            html.append("<ul>");
            for (Favorite favorite : favorites) {
                html.append("<li>").append(escapeHtml(favorite.label)).append(" — ").append(escapeHtml(favorite.city)).append("</li>");
            }
            html.append("</ul>");
        }
        html.append("</div></section></main></body></html>");
        return html.toString();
    }

    private static List<Favorite> loadFavorites() throws IOException {
        List<Favorite> favorites = new ArrayList<>();
        if (!Files.exists(FAVORITES_FILE)) {
            return favorites;
        }
        for (String line : Files.readAllLines(FAVORITES_FILE, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            Favorite favorite = Favorite.fromStorage(line);
            if (favorite != null) {
                favorites.add(favorite);
            }
        }
        return favorites;
    }

    private static void saveFavorites(List<Favorite> favorites) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(FAVORITES_FILE, StandardCharsets.UTF_8)) {
            for (Favorite favorite : favorites) {
                writer.write(favorite.toStorageLine());
                writer.newLine();
            }
        }
    }

    private static String favoritesToJson(List<Favorite> favorites) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (int i = 0; i < favorites.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(favorites.get(i).toJson());
        }
        sb.append("]");
        return sb.toString();
    }

    private static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String escapeJson(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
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
        String timezone = extractJsonString(first, "timezone");
        double latitude = extractJsonDouble(first, "latitude");
        double longitude = extractJsonDouble(first, "longitude");
        return new GeocodeResult(name, admin1, country, timezone, latitude, longitude);
    }

    private static WeatherData fetchWeather(GeocodeResult geo) throws IOException, InterruptedException {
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

        return new WeatherData(temperature, weatherDescription((int) weatherCode), windSpeed, pressure, humidity, time, chartLabels, chartTemps);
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
        if (timeText == null || timeText.length() < 19) {
            return 0;
        }
        String normalized = timeText.replace("T", " ");
        try {
            return java.time.LocalDateTime.parse(normalized, java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (Exception ex) {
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
        if (start < 0) {
            return null;
        }
        start = json.indexOf('[', start);
        if (start < 0) {
            return null;
        }
        int end = findClosing(json, start, '[', ']');
        return end < 0 ? null : json.substring(start + 1, end);
    }

    private static String extractJsonObject(String json, String key) {
        int start = indexOfKey(json, key);
        if (start < 0) {
            return null;
        }
        start = json.indexOf('{', start);
        if (start < 0) {
            return null;
        }
        int end = findClosing(json, start, '{', '}');
        return end < 0 ? null : json.substring(start + 1, end);
    }

    private static String extractFirstObject(String arrayJson) {
        int start = arrayJson.indexOf('{');
        if (start < 0) {
            return null;
        }
        int end = findClosing(arrayJson, start, '{', '}');
        return end < 0 ? null : arrayJson.substring(start + 1, end);
    }

    private static String extractJsonString(String json, String key) {
        int idx = indexOfKey(json, key);
        if (idx < 0) {
            return null;
        }
        idx = json.indexOf(':', idx);
        if (idx < 0) {
            return null;
        }
        idx++;
        while (idx < json.length() && Character.isWhitespace(json.charAt(idx))) {
            idx++;
        }
        if (idx >= json.length() || json.charAt(idx) != '"') {
            return null;
        }
        idx++;
        StringBuilder sb = new StringBuilder();
        while (idx < json.length()) {
            char ch = json.charAt(idx);
            if (ch == '"') {
                return sb.toString();
            }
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
        if (idx < 0) {
            return 0;
        }
        idx = json.indexOf(':', idx);
        if (idx < 0) {
            return 0;
        }
        idx++;
        while (idx < json.length() && Character.isWhitespace(json.charAt(idx))) {
            idx++;
        }
        int end = idx;
        while (end < json.length() && ",}]\n\r\t ".indexOf(json.charAt(end)) < 0) {
            end++;
        }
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
        if (array == null || array.isBlank()) {
            return values;
        }
        int idx = 0;
        while (idx < array.length()) {
            while (idx < array.length() && Character.isWhitespace(array.charAt(idx))) {
                idx++;
            }
            if (idx >= array.length()) {
                break;
            }
            if (array.charAt(idx) != '"') {
                int nextComma = array.indexOf(',', idx);
                if (nextComma < 0) {
                    nextComma = array.length();
                }
                values.add(array.substring(idx, nextComma).trim());
                idx = nextComma + 1;
                continue;
            }
            idx++;
            StringBuilder item = new StringBuilder();
            while (idx < array.length()) {
                char ch = array.charAt(idx);
                if (ch == '"') {
                    break;
                }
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
            if (idx < 0) {
                break;
            }
            idx++;
        }
        return values;
    }

    private static List<Double> extractJsonDoubleArray(String json, String key) {
        String array = extractJsonArray(json, key);
        List<Double> values = new ArrayList<>();
        if (array == null || array.isBlank()) {
            return values;
        }
        int start = 0;
        while (start < array.length()) {
            int end = array.indexOf(',', start);
            if (end < 0) {
                end = array.length();
            }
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
        if (timeText == null || timeText.length() < 16) {
            return timeText;
        }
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
        private final String timezone;
        private final double latitude;
        private final double longitude;

        private GeocodeResult(String name, String admin1, String country, String timezone, double latitude, double longitude) {
            this.name = name;
            this.admin1 = admin1;
            this.country = country;
            this.timezone = timezone;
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

    private static class WeatherData {
        private final double temperature;
        private final String condition;
        private final double windSpeed;
        private final double pressure;
        private final double humidity;
        private final String updateTime;
        private final List<String> hourLabels;
        private final List<Double> hourTemperatures;
        private String location;

        private WeatherData(double temperature, String condition, double windSpeed, double pressure, double humidity, String updateTime,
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

    private static class Favorite {
        private final String id;
        private String label;
        private final String city;
        private final String latitude;
        private final String longitude;
        private final String timezone;

        private Favorite(String id, String label, String city, String latitude, String longitude, String timezone) {
            this.id = id;
            this.label = label;
            this.city = city;
            this.latitude = latitude;
            this.longitude = longitude;
            this.timezone = timezone;
        }

        private static Favorite fromForm(Map<String, String> form) {
            String label = form.get("label");
            String city = form.get("city");
            String latitude = form.get("latitude");
            String longitude = form.get("longitude");
            String timezone = form.get("timezone");
            if (label == null || city == null || latitude == null || longitude == null || timezone == null) {
                return null;
            }
            return new Favorite(String.valueOf(System.currentTimeMillis()), label, city, latitude, longitude, timezone);
        }

        private static Favorite fromStorage(String line) {
            String[] parts = line.split("\t", -1);
            if (parts.length != 6) {
                return null;
            }
            return new Favorite(unescape(parts[0]), unescape(parts[1]), unescape(parts[2]), unescape(parts[3]), unescape(parts[4]), unescape(parts[5]));
        }

        private String key() {
            return city + "|" + latitude + "|" + longitude + "|" + timezone;
        }

        private String toJson() {
            return "{"
                    + "\"id\":\"" + escapeJson(id) + "\"," 
                    + "\"label\":\"" + escapeJson(label) + "\"," 
                    + "\"city\":\"" + escapeJson(city) + "\"," 
                    + "\"latitude\":\"" + escapeJson(latitude) + "\"," 
                    + "\"longitude\":\"" + escapeJson(longitude) + "\"," 
                    + "\"timezone\":\"" + escapeJson(timezone) + "\""
                    + "}";
        }

        private String toStorageLine() {
            return escape(id) + "\t" + escape(label) + "\t" + escape(city) + "\t" + escape(latitude) + "\t" + escape(longitude) + "\t" + escape(timezone);
        }

        private static String escape(String value) {
            return value == null ? "" : value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
        }

        private static String unescape(String value) {
            return value == null ? "" : value.replace("\\t", "\t").replace("\\n", "\n").replace("\\\\", "\\");
        }
    }
}
