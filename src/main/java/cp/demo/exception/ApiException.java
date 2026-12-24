package cp.demo.exception;

import org.springframework.http.HttpStatus;

/**
 * Custom exception that stores an HTTP status and error message.
 * Used by controllers to return the appropriate HTTP response.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}