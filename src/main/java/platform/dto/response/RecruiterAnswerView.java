package platform.dto.response;

import java.util.List;

public record RecruiterAnswerView(String question, List<String> answers, boolean knockoutFailed) {}
