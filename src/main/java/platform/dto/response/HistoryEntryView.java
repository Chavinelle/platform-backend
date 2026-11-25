package platform.dto.response;

import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;

public record HistoryEntryView(LocalDateTime date, String label, String stageName, ApplicationStatus status,
                               String message) {}