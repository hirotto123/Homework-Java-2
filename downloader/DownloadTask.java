package downloader;

import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.concurrent.Callable;

public class DownloadTask implements Callable<DownloadResult> {
    private final String url;
    private final String destDir;
    private final int maxRetries;
    
    // HttpClient потокобезопасен
    private static final HttpClient httpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    public DownloadTask(String url, String destDir, int maxRetries) {
        this.url = url;
        this.destDir = destDir;
        this.maxRetries = maxRetries;
    }

    @Override
    public DownloadResult call() {
        int attempts = 0;
        while (attempts < maxRetries) {
            if (Thread.currentThread().isInterrupted()) {
                return new DownloadResult(url, DownloadResult.Status.CANCELLED, 0, "Задача отменена");
            }

            try {
                String fileName = url.substring(url.lastIndexOf('/') + 1);
                if (fileName.isEmpty() || !fileName.contains(".")) {
                    fileName = "downloaded_file_" + System.currentTimeMillis();
                }
                Path filePath = Paths.get(destDir, fileName);

                HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .GET()
                    .timeout(Duration.ofSeconds(30))
                    .build();

                HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

                if (response.statusCode() >= 400) {
                    throw new RuntimeException("HTTP ошибка: " + response.statusCode());
                }

                long contentLength = response.headers().firstValueAsLong("content-length").orElse(-1);
                long totalBytes = 0;

                try (InputStream in = response.body();
                     FileOutputStream out = new FileOutputStream(filePath.toFile())) {
                    
                    byte[] buffer = new byte[8192];
                    int bytesRead;
                    
                    while ((bytesRead = in.read(buffer)) != -1) {
                        if (Thread.currentThread().isInterrupted()) {
                            throw new InterruptedException("Загрузка прервана пользователем");
                        }
                        out.write(buffer, 0, bytesRead);
                        totalBytes += bytesRead;

                        if (contentLength > 0) {
                            int percent = (int) ((totalBytes * 100) / contentLength);
                            System.out.printf("\r[%s] Прогресс: %3d%% (%d / %d байт)", fileName, percent, totalBytes, contentLength);
                        } else {
                            System.out.printf("\r[%s] Скачано: %d байт (размер неизвестен)", fileName, totalBytes);
                        }
                    }
                }
                System.out.printf("\n Успешно сохранен: %s%n", fileName);
                return new DownloadResult(url, DownloadResult.Status.SUCCESS, totalBytes, null);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new DownloadResult(url, DownloadResult.Status.CANCELLED, 0, "Загрузка прервана");
            } catch (Exception e) {
                attempts++;
                String errorMsg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                System.out.printf("\n[!] Ошибка для %s (попытка %d из %d): %s%n", url, attempts, maxRetries, errorMsg);
                if (attempts >= maxRetries) {
                    return new DownloadResult(url, DownloadResult.Status.FAILED, 0, e.getMessage());
                }
                // Экспоненциальная задержка
                try { 
                    Thread.sleep(1000L * (1L << (attempts - 1))); 
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return new DownloadResult(url, DownloadResult.Status.CANCELLED, 0, "Прервано во время ожидания");
                }
            }
        }
        return new DownloadResult(url, DownloadResult.Status.FAILED, 0, "Превышено кол-во попыток");
    }
}