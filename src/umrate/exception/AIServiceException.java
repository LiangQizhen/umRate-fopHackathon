package umrate.exception;

/**
 * Thrown when the AI helper cannot produce an answer:
 * the API key is missing, the HTTP request fails, the server answers with a
 * non-200 status, or the reply JSON cannot be parsed.
 * Thrown in: AIHelper.ask()
 * Callers catch it and use the offline fallback so the program keeps running.
 */
public class AIServiceException extends Exception {

    public AIServiceException(String message) {
        super(message);
    }

    public AIServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
