package soa.exception;

/** Thrown when every instance of a service could not be reached. Returned as 503. */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String serviceName, Throwable cause) {
        super("Service '" + serviceName + "' is registered but not reachable"
                + (cause == null ? "" : ": " + cause.getMessage()), cause);
    }
}
