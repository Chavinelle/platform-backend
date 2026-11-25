package platform.dto.response;

/**
 * Résultat d'un ajout manuel.
 * {@code existingAccount} : l'adresse correspondait déjà à un compte candidat, la candidature y a été rattachée.
 */
public record ManualApplicationResponse(Long applicationId, boolean existingAccount, String message) {}
