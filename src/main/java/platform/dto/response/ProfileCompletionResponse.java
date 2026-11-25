package platform.dto.response;

import java.util.List;

public record ProfileCompletionResponse(int percentage, List<CompletionItem> items) {}