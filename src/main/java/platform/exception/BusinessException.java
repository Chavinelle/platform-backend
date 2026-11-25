package platform.exception;

public class BusinessException extends RuntimeException {   // règle de gestion violée
    public BusinessException(String message) { super(message); }
}