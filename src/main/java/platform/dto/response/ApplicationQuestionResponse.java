package platform.dto.response;

import platform.enums.QuestionType;

import java.util.List;

public record ApplicationQuestionResponse(Long id, String label, QuestionType type, boolean required,
                                          List<ApplicationOptionResponse> options) {}