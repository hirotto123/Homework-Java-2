package downloader;

public record DownloadResult(String url, Status status, long bytesDownloaded, String errorMessage) {
    public enum Status {
        SUCCESS, FAILED, CANCELLED
    }
}