package umrate.ai;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import umrate.exception.AIServiceException;

/**
 * The single outbound AI helper required by the hackathon contract:
 * every AI request in UM-Rate goes through {@link #ask(String)}.
 * It uses java.net.HttpURLConnection with connect and read timeouts, and the JSON
 * request and reply are built and parsed with plain String methods (indexOf / substring),
 * so no external JSON library is needed.
 * ask() throws AIServiceException when the key is missing, the request fails,
 * the response is unsuccessful, or the reply cannot be parsed.
 * The API key is never printed or logged.
 * Owner: Member C.
 */
public class AIHelper {

    private static final String URL = "https://api.ilmu.ai/v1/chat/completions";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 20_000;

    private final String apiKey;   // null or empty = no key configured
    private final String model;

    public AIHelper(String apiKey, String model) {
        this.apiKey = apiKey == null || apiKey.trim().isEmpty() ? null : apiKey.trim();
        this.model = model == null || model.trim().isEmpty() ? "ilmu-mini-v3.3" : model.trim();
    }

    public boolean hasKey() {
        return apiKey != null;
    }

    /**
     * Sends one prompt to the AI service and returns its text answer.
     * @throws AIServiceException when no key is set, the connection fails, the server
     *         answers with a non-200 status, or the reply JSON cannot be parsed.
     */
    public String ask(String prompt) throws AIServiceException {
        if (apiKey == null) {
            throw new AIServiceException("No AI API key configured");
        }
        if (prompt == null) {
            throw new AIServiceException("Empty AI prompt");
        }

        String body = "{\"model\":\"" + escapeJson(model) + "\","
                + "\"messages\":[{\"role\":\"user\",\"content\":\"" + escapeJson(prompt) + "\"}],"
                + "\"temperature\":0.2,"
                + "\"max_tokens\":1024}";

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) java.net.URI.create(URL).toURL().openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);

            byte[] payload = body.getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(payload);
            }

            int status = connection.getResponseCode();
            String response = readStream(connection, status);
            if (status != 200) {
                // Never include the request headers or key in the message.
                throw new AIServiceException("AI request failed with HTTP status " + status);
            }

            String content = extractContent(response);
            if (content == null) {
                throw new AIServiceException("Could not parse the AI reply");
            }
            return content;

        } catch (IOException e) {
            throw new AIServiceException("AI request failed: " + e.getMessage(), e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** Reads the response body from the right stream for the HTTP status. */
    private static String readStream(HttpURLConnection connection, int status) throws IOException {
        java.io.InputStream in = status >= 400
                ? connection.getErrorStream()
                : connection.getInputStream();
        if (in == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = in.read(buffer)) != -1) {
            sb.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
        }
        in.close();
        return sb.toString();
    }

    /**
     * Reads choices[0].message.content out of the Chat Completions JSON reply with
     * indexOf / substring only. Looks for the "content" key after "message", so a separate
     * "reasoning_content" field is never mistaken for the answer.
     * Returns null when the content key is missing, not a string, or empty.
     */
    private static String extractContent(String json) {
        int messagePos = json.indexOf("\"message\"");
        if (messagePos == -1) {
            return null;
        }
        int keyPos = json.indexOf("\"content\"", messagePos);
        if (keyPos == -1) {
            return null;
        }
        int colon = json.indexOf(':', keyPos);
        if (colon == -1) {
            return null;
        }

        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length() || json.charAt(start) != '"') {
            return null;   // "content":null
        }
        start++;

        StringBuilder sb = new StringBuilder();
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                char next = json.charAt(i + 1);
                if (next == 'n') {
                    sb.append('\n');
                } else if (next == 't') {
                    sb.append('\t');
                } else if (next == 'r') {
                    sb.append('\r');
                } else if (next == 'u' && i + 5 < json.length()) {
                    try {
                        sb.append((char) Integer.parseInt(json.substring(i + 2, i + 6), 16));
                        i += 4;
                    } catch (NumberFormatException e) {
                        sb.append(next);
                    }
                } else {
                    sb.append(next);
                }
                i++;
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        String text = sb.toString().trim();
        return text.isEmpty() ? null : text;
    }

    /** Makes plain text safe to put inside a JSON string. */
    private static String escapeJson(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') {
                sb.append("\\\"");
            } else if (c == '\\') {
                sb.append("\\\\");
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                sb.append("\\r");
            } else if (c == '\t') {
                sb.append("\\t");
            } else if (c < 0x20) {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // ai_log.txt: every AI reply SHOWN to a user is appended here
    // ------------------------------------------------------------------

    private static final String LOG_FILE = "ai_log.txt";
    private static final DateTimeFormatter LOG_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Appends one AI reply that was displayed to a user. The line records the feature
     * (MODERATION or SUMMARY), a short context label such as the item id, and the reply text
     * on one line with "|" separators. Never log the API key or the prompt.
     * Log-writing failures are swallowed so the program keeps running.
     */
    public static void logShownReply(String feature, String context, String reply) {
        if (feature == null || reply == null) {
            return;
        }
        String safeContext = oneLine(context);
        String safeReply = oneLine(reply);
        if (safeReply.isEmpty()) {
            return;
        }
        String line = LocalDateTime.now().format(LOG_TIME) + " | " + feature
                + (safeContext.isEmpty() ? "" : " | " + safeContext)
                + " | " + safeReply + System.lineSeparator();
        try {
            java.nio.file.Files.write(
                    java.nio.file.Paths.get(LOG_FILE),
                    line.getBytes(StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException | SecurityException e) {
            // A missing or read-only log file must not crash the application.
        }
    }

    private static String oneLine(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\r", " ").replace("\n", " ").replace('|', '/').trim();
    }
}
