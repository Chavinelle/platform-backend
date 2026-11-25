package platform.dto.response;

import platform.enums.InterviewOpinion;

import java.time.LocalDateTime;

public record InterviewReportView(Long id, String authorName, InterviewOpinion opinion, String content,
                                  LocalDateTime createdAt, LocalDateTime updatedAt, boolean mine) {}
