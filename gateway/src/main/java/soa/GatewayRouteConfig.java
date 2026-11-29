
package soa;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.rewritePath;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;

@Configuration
// Target URLs come from env variables in Docker/AWS (AUTH_SERVICE_URL, ORDER_SERVICE_URL, RESTAURANT_SERVICE_URL);
// in Eclipse the localhost defaults are used.
public class GatewayRouteConfig {

    // ================= AUTH SERVICE =================
    // POST /auth/login
    // POST /auth/register
    // GET  /auth/profile        (needs token)
    // GET  /auth/validate       (needs token)
    // GET  /auth/admin/users    (needs ADMIN token)

    @Bean
    public RouterFunction<ServerResponse> authRoute(
            @Value("${AUTH_SERVICE_URL:http://localhost:8004}") String authUrl) {
        return route("auth-service")
                .POST("/auth/login", http())
                .POST("/auth/register", http())
                .GET("/auth/profile", http())
                .GET("/auth/validate", http())
                .GET("/auth/admin/users", http())
                .before(uri(authUrl))
                .build();
    }


    // ================= ORDERS SERVICE =================
    // GET  /gateway/ORDERSERVICE/orders
    // POST /gateway/ORDERSERVICE/orders

    @Bean
    public RouterFunction<ServerResponse> ordersRoute(
            @Value("${ORDER_SERVICE_URL:http://localhost:8002}") String orderUrl) {
        return route("orders-service")
                .GET("/gateway/ORDERSERVICE/orders", http())
                .POST("/gateway/ORDERSERVICE/orders", http())
                .before(rewritePath(
                        "/gateway/ORDERSERVICE/orders",
                        "/api/orders"
                ))
                .before(uri(orderUrl))
                .build();
    }


    // ================= RESTAURANT SERVICE =================
    // GET    /gateway/RESTAURANTSERVICE/restaurants
    // POST   /gateway/RESTAURANTSERVICE/restaurants
    // PUT    /gateway/RESTAURANTSERVICE/restaurants/{id}
    // DELETE /gateway/RESTAURANTSERVICE/restaurants/{id}

    @Bean
    public RouterFunction<ServerResponse> restaurantRoute(
            @Value("${RESTAURANT_SERVICE_URL:http://localhost:8001}") String restaurantUrl) {
        return route("restaurant-service")
                .GET(
                        "/gateway/RESTAURANTSERVICE/restaurants",
                        http()
                )
                .POST(
                        "/gateway/RESTAURANTSERVICE/restaurants",
                        http()
                )
                .PUT(
                        "/gateway/RESTAURANTSERVICE/restaurants/{id}",
                        http()
                )
                .DELETE(
                        "/gateway/RESTAURANTSERVICE/restaurants/{id}",
                        http()
                )
                .before(rewritePath(
                        "/gateway/RESTAURANTSERVICE/restaurants(?<remaining>/.*)?",
                        "/api/restaurants${remaining}"
                ))
                .before(uri(restaurantUrl))
                .build();
    }
}