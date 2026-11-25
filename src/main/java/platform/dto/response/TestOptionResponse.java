package platform.dto.response;

/** Vue recruteur : {@code correct} n'est jamais envoyé au candidat (voir 7.6). */
public record TestOptionResponse(Long id, String label, boolean correct) {}
