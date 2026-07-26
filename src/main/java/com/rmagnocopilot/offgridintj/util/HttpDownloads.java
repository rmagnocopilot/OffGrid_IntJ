package com.rmagnocopilot.offgridintj.util;

import com.intellij.openapi.progress.ProgressIndicator;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

public final class HttpDownloads {
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    private HttpDownloads() {}

    public static String getText(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2)).GET().build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) throw new IOException("HTTP " + response.statusCode() + " em " + url);
        return response.body();
    }

    public static void download(String url, Path target, ProgressIndicator indicator, String label)
            throws IOException, InterruptedException {
        Files.createDirectories(target.getParent());
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofHours(2)).GET().build();
        HttpResponse<InputStream> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() / 100 != 2) throw new IOException("HTTP " + response.statusCode() + " em " + url);
        long total = response.headers().firstValueAsLong("Content-Length").orElse(-1);
        try (InputStream input = response.body(); var output = Files.newOutputStream(target)) {
            byte[] buffer = new byte[1024 * 1024];
            long done = 0;
            int read;
            while ((read = input.read(buffer)) >= 0) {
                indicator.checkCanceled();
                if (read == 0) continue;
                output.write(buffer, 0, read);
                done += read;
                indicator.setText(label);
                if (total > 0) indicator.setFraction(Math.min(1d, (double) done / total));
            }
        }
    }
}
