package cp.demo.exception;

import org.springframework.http.HttpStatus;

/**
 * REFACTOR NOTE (new class)
 *
 * Services now hold the business rules, but some rules must end in a
 * specific HTTP status (for example 404 "Section not found" or
 * 409 "Already has an active session"). Before the refactor the controllers
 * chose that status inline. Now the service throws an ApiException that
 * carries the status and message, and the controller only turns it into a
 * ResponseEntity. The status codes and messages are exactly the same as before.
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