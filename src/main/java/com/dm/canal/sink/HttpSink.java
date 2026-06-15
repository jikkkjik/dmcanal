package com.dm.canal.sink;

import com.dm.canal.config.CanalConfig;
import com.dm.canal.model.CanalMessage;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class HttpSink implements CanalSink {

    private final String webhookUrl;
    private final int timeoutMs;

    public HttpSink(CanalConfig config) {
        this.webhookUrl = config.getHttpSinkUrl();
        this.timeoutMs = config.getHttpSinkTimeoutMs();
    }

    @Override
    public void onEvent(CanalMessage message) {
        if (webhookUrl == null || webhookUrl.isEmpty()) return;

        try {
            String json = message.toJson();
            URL url = new URL(webhookUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setDoOutput(true);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);

            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = json.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                System.err.println("[HttpSink] POST failed, status=" + code + ", url=" + webhookUrl);
            }
            conn.disconnect();
        } catch (Exception e) {
            System.err.println("[HttpSink] Error posting to " + webhookUrl + ": " + e.getMessage());
        }
    }
}
