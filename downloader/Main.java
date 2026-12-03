package downloader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public class Main {
    public static void main(String[] args) throws Exception {
        String destDir = "downloads";
        Files.createDirectories(Paths.get(destDir));

        // Создаем тестовый файл со списком URL
        Path urlsFile = Paths.get("urls.txt");
        List<String> testUrls = List.of(
            "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf",
            "https://www.w3schools.com/w3css/img_lights.jpg",
            "https://commons.wikimedia.org/wiki/Special:FilePath/Big_buck_bunny_720p_5mb.webm",
            "https://commons.wikimedia.org/wiki/Special:FilePath/Big_Buck_Bunny_-_closing_credits.webm",
            "https://commons.wikimedia.org/wiki/Special:FilePath/nonexistent_file_xyz.jpg"
        );
        Files.write(urlsFile, testUrls);
        System.out.println("Список URL записан в: " + urlsFile.toAbsolutePath());

        // Читаем URL из файла
        List<String> urlsToDownload = Files.readAllLines(urlsFile);

        // Настраиваем менеджер (макс. 2 потока, 3 попытки)
        int maxConcurrent = 2;
        int maxRetries = 3;
        DownloadManager manager = new DownloadManager(maxConcurrent);

        // Запускаем загрузку в отдельном потоке
        Thread downloadThread = new Thread(() -> {
            manager.startDownloads(urlsToDownload, destDir, maxRetries);
        });
        downloadThread.start();

        // Демонстрация отмены одной из загрузок через 2 секунды
        Thread.sleep(2000);
        String urlToCancel = "https://commons.wikimedia.org/wiki/Special:FilePath/Big_Buck_Bunny_-_closing_credits.webm";
        manager.cancelDownload(urlToCancel);

        // Ждем завершения всех потоков
        downloadThread.join();

        // Формируем итоговый отчет
        manager.printReport();
    }
}