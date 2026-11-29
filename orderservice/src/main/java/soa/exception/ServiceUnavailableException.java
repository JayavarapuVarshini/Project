package soa.exception;

/** Thrown when another microservice (found through Eureka) cannot be reached. */
public class ServiceUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
