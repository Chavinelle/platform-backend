package platform.dto.response;

public record CompletionItem(String key, String label, int points, boolean done) {}