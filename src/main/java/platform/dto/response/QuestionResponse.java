package platform.dto.response;

import platform.enums.QuestionType;

import java.util.List;

public record QuestionResponse(Long id, String label, QuestionType type, boolean required,
                               boolean knockout, String expectedAnswer,
                               List<QuestionOptionResponse> options) {}