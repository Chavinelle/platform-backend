package platform.exception;

public class ConflictException extends RuntimeException {   // ex : e-mail déjà utilisé
    public ConflictException(String message) { super(message); }
}