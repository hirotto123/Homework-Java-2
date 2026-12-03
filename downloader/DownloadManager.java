package downloader;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

public class DownloadManager {
    private final ExecutorService executor;
    private final Map<String, Future<DownloadResult>> activeDownloads = new ConcurrentHashMap<>();
    private final List<DownloadResult> results = new CopyOnWriteArrayList<>();

    public DownloadManager(int maxConcurrentDownloads) {
        this.executor = Executors.newFixedThreadPool(maxConcurrentDownloads);
    }

    public void startDownloads(List<String> urls, String destDir, int maxRetries) {
        System.out.println("=== Начало загрузки ===");
        for (String url : urls) {
            DownloadTask task = new DownloadTask(url, destDir, maxRetries);
            Future<DownloadResult> future = executor.submit(task);
            activeDownloads.put(url, future);
        }
        
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.MINUTES)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public void cancelDownload(String url) {
        Future<DownloadResult> future = activeDownloads.get(url);
        if (future != null && !future.isDone()) {
            boolean cancelled = future.cancel(true);
            System.out.println("\n[УВЕДОМЛЕНИЕ] Отмена загрузки: " + url + " -> " + (cancelled ? "УСПЕШНО" : "НЕ УДАЛОСЬ (уже завершен)"));
        }
    }

    public void printReport() {
        System.out.println("          ИТОГОВЫЙ ОТЧЁТ");
        
        int success = 0, failed = 0, cancelled = 0;
        long totalBytes = 0;

        for (Map.Entry<String, Future<DownloadResult>> entry : activeDownloads.entrySet()) {
            try {
                DownloadResult result = entry.getValue().get();
                results.add(result);
                
                String icon = switch (result.status()) {
                    case SUCCESS -> "[OK]";
                    case FAILED  -> "[ERR]";
                    case CANCELLED -> "[X]";
                };
                
                System.out.printf("%s %-10s | Байт: %-10d | %s%n", 
                        icon, result.status(), result.bytesDownloaded(), result.url());

                if (result.status() == DownloadResult.Status.SUCCESS) {
                    success++;
                    totalBytes += result.bytesDownloaded();
                } else if (result.status() == DownloadResult.Status.FAILED) {
                    failed++;
                } else {
                    cancelled++;
                }
            } catch (CancellationException e) {
                System.out.printf("%-10s | Байт: %-10d | %s (Отменено)%n", "CANCELLED", 0, entry.getKey());
                cancelled++;
            } catch (Exception e) {
                System.out.printf("%-10s | Ошибка: %s%n", "ERROR", e.getMessage());
                failed++;
            }
        }

        System.out.println("----------------------------------------");
        System.out.printf("ВСЕГО: %d | Успешно: %d | Ошибок: %d | Отменено: %d | Объем: %.2f МБ%n",
                activeDownloads.size(), success, failed, cancelled, totalBytes / (1024.0 * 1024.0));
        System.out.println("========================================");
    }
}