package soa.exception;

/** Thrown when a service name is not registered in Eureka. Returned as 503. */
public class ServiceNotFoundException extends RuntimeException {

    private final String serviceName;

    public ServiceNotFoundException(String serviceName) {
        super("No service found: '" + serviceName + "' is not registered in Eureka");
        this.serviceName = serviceName;
    }

    public String getServiceName() {
        return serviceName;
    }
}
