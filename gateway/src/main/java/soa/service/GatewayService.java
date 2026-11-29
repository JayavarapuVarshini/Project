package soa.service;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import soa.exception.ServiceNotFoundException;
import soa.exception.ServiceUnavailableException;

@Service
public class GatewayService {

   private static final Logger log = LoggerFactory.getLogger(GatewayService.class);

   DiscoveryClient DC;
   RestClient client;

   // round-robin counter per service (load balancing between instances)
   private final Map<String, AtomicInteger> counters = new ConcurrentHashMap<>();

   @Autowired
   public GatewayService(DiscoveryClient DC,
                         @Value("${gateway.client.connect-timeout-ms:3000}") long connectTimeoutMs,
                         @Value("${gateway.client.read-timeout-ms:10000}") long readTimeoutMs)
   {
     this(DC, createClient(connectTimeoutMs, readTimeoutMs));
   }

   public GatewayService(DiscoveryClient DC, RestClient client)
   {
     this.DC=DC;
     this.client=client;
   }

   private static RestClient createClient(long connectTimeoutMs, long readTimeoutMs)
   {
     SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
     factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
     factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
     return RestClient.builder().requestFactory(factory).build();
   }

   /**
    * Finds the service in Eureka (service discovery), picks an instance with
    * round-robin (load balancing) and calls it. If an instance is down, the next
    * instance is tried (failover).
    */
   public Object invokeService(HttpMethod method,String service,String operation,Object data)
   {
     List<ServiceInstance> services=DC.getInstances(service);
     if(services == null || services.isEmpty())
       throw new ServiceNotFoundException(service);

     int start = Math.floorMod(
         counters.computeIfAbsent(service.toUpperCase(Locale.ROOT), k -> new AtomicInteger()).getAndIncrement(),
         services.size());

     ResourceAccessException lastError = null;
     for (int i = 0; i < services.size(); i++)
     {
       ServiceInstance instance=services.get((start + i) % services.size());
       String URL=String.format("%s/api/%s", instance.getUri(),operation);
       try
       {
         return call(method, URL, data);
       }
       catch (ResourceAccessException e)
       {
         // instance not reachable -> try the next instance
         log.warn("Instance {} of {} not reachable: {}", instance.getUri(), service, e.getMessage());
         lastError = e;
       }
     }
     throw new ServiceUnavailableException(service, lastError);
   }

   private Object call(HttpMethod method, String URL, Object data)
   {
     if(method==HttpMethod.POST)
     {
       RestClient.RequestBodySpec spec = client.post().uri(URL);
       if (data != null)
         spec = spec.body(data);
       return spec.retrieve().body(String.class);
     }
     if(method == HttpMethod.PUT)
     {
       RestClient.RequestBodySpec spec = client.put().uri(URL);
       if (data != null)
         spec = spec.body(data);
       return spec.retrieve().body(String.class);
     }
     if(method == HttpMethod.DELETE)
          return client.delete()
                  .uri(URL)
                  .retrieve()
                  .body(String.class);
     return client.get().uri(URL).retrieve().body(String.class);
   }
}
