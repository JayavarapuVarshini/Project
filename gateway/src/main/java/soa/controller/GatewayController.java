package soa.controller;

import java.util.Map;

import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import soa.service.GatewayService;

@RestController
@RequestMapping("gateway")
public class GatewayController {
 GatewayService GS;
 public GatewayController(GatewayService GS)
 {
   this.GS=GS;
 }
 
 @GetMapping("{service}/{operation}")
 public Object getService(@PathVariable String service,@PathVariable String operation)
 {
   return GS.invokeService(HttpMethod.GET, service, operation, null);
 }
 @PostMapping("{service}/{operation}")
 public Object postService(@PathVariable String service,@PathVariable String operation,@RequestBody Map<String,Object>data)
 {
   return GS.invokeService(HttpMethod.POST, service, operation, data);
 }
 @PutMapping("{service}/{operation}/{id}")
 public Object putService(
         @PathVariable String service,
         @PathVariable String operation,
         @PathVariable Long id,
         @RequestBody Map<String, Object> data)
 {
     data.put("id", id);

     return GS.invokeService(
         HttpMethod.PUT,
         service,
         operation + "/" + id,
         data
     );
 }
 @DeleteMapping("{service}/{operation}/{id}")
 public Object deleteService(
         @PathVariable String service,
         @PathVariable String operation,
         @PathVariable Long id)
 {
     return GS.invokeService(
         HttpMethod.DELETE,
         service,
         operation + "/" + id,
         null
     );
 }
 // GET /gateway/ORDERSERVICE/orders/5, /gateway/RESTAURANTSERVICE/menuitems/3 ...
 @GetMapping("{service}/{operation}/{id}")
 public Object getById(@PathVariable String service, @PathVariable String operation, @PathVariable String id)
 {
   return GS.invokeService(HttpMethod.GET, service, operation + "/" + id, null);
 }

 // GET /gateway/ORDERSERVICE/orders/user/1, /gateway/RESTAURANTSERVICE/restaurants/1/menu ...
 @GetMapping("{service}/{operation}/{id}/{sub}")
 public Object getNested(@PathVariable String service, @PathVariable String operation,
                         @PathVariable String id, @PathVariable String sub)
 {
   return GS.invokeService(HttpMethod.GET, service, operation + "/" + id + "/" + sub, null);
 }

 // PUT /gateway/ORDERSERVICE/orders/5/status  {"status":"DELIVERED"}  (ADMIN)
 @PutMapping("{service}/{operation}/{id}/{sub}")
 public Object putNested(@PathVariable String service, @PathVariable String operation,
                         @PathVariable String id, @PathVariable String sub,
                         @RequestBody Map<String, Object> data)
 {
   return GS.invokeService(HttpMethod.PUT, service, operation + "/" + id + "/" + sub, data);
 }
}
