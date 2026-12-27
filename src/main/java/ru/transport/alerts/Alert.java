package ru.transport.alerts;

import java.time.LocalDateTime;
import java.util.List;

/** Карточка инцидента. Вложения и журнал загружаются отдельно от их двоичного содержимого. */
public record Alert(Long id, Bus bus, EventType type, LocalDateTime timestamp,
                    String location, String description, StatusType status,
                    List<String> photoUrls, User assignedTo, String source,
                    List<Media> media, List<History> history, String resolution,
                    LocalDateTime resolvedAt, String reportUrl) {
    public record Media(long id, String name, String mime, String url) {
        public boolean video() { return mime.startsWith("video/"); }
    }
    public record History(LocalDateTime timestamp, String text) {}
    public String sensorName() {
        return switch (source) {
            case "camera" -> "Камера салона";
            case "button" -> "Кнопка вызова";
            default -> "Акселерометр";
        };
    }
}
