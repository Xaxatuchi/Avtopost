package ru.transport.alerts;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

public enum StatusType {
    NEW("Новый"), IN_PROGRESS("В работе"), RESOLVED("Закрыт");
    public final String label;
    StatusType(String label) { this.label = label; }
    @JsonValue public String code() { return name().toLowerCase(Locale.ROOT); }
    public static StatusType parse(String value) {
        for (var s : values()) if (s.code().equals(value)) return s;
        throw ApiError.bad("Допустимые статусы — new, in_progress и resolved.");
    }
}
