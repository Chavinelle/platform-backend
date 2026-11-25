package platform.dto.response;

import java.util.List;

public record ApplicationAnswerView(String question, List<String> answers) {}