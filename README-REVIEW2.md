# CraveDash – SOA Programming & Microservices – Review 2

**Deployment URL:** `http://<EC2-public-IP>:8000` (gateway) · **Eureka:** `http://<EC2-public-IP>:9000` – fill in after `terraform apply` (see [DEPLOYMENT.md](DEPLOYMENT.md)).

## Services and ports

| Service | Port | Eureka name |
|---|---|---|
| eurekaserver | 9000 | – (dashboard: http://localhost:9000) |
| gateway | 8000 | GATEWAY |
| restaurantservice | 8001 | RESTAURANTSERVICE |
| orderservice | 8002 | ORDERSERVICE |
| AuthService | 8004 | AUTHSERVICE |
| PaymentService | 8005 | PAYMENTSERVICE |
| **trafficservice (NEW)** | **8006** | **TRAFFICSERVICE** |

**Start order:** eurekaserver → AuthService, restaurantservice, orderservice, PaymentService, trafficservice → gateway.
Open http://localhost:9000: all 6 services should be listed.

## Eclipse setup (one time)

1. **File → Import → Maven → Existing Maven Projects**, choose the `trafficservice` folder → Finish.
2. Select **all projects** → right-click → **Maven → Update Project…** (Alt+F5), tick *Force Update* → OK.
   (The poms have new dependencies: `h2` for tests, `jjwt` + `actuator` in the gateway.)
3. Run `TrafficServiceApplication` like the other services (Run As → Spring Boot App).

## New task: traffic control service

**Task:** limit customers on certain days when there are more customers.

How it works:
- Every request to `/gateway/**` is first checked by the gateway: it asks **TRAFFICSERVICE** (found through Eureka) whether this customer (the username in the JWT) is still within the limit.
- **Peak days** (Friday, Saturday, Sunday, plus special festival/sale dates) use **stricter limits** than normal days.
- If the limit is reached, the gateway returns **HTTP 429 Too Many Requests** and the microservice is **not called**.
- Every response carries `X-RateLimit-Limit`, `X-RateLimit-Remaining` and `X-Traffic-Day-Type` headers. A 429 also carries `Retry-After`.

| Limit (in `trafficservice/application.properties`) | Normal day | Peak day |
|---|---|---|
| Requests per customer per minute | 10 | **5** |
| Requests per customer per day | 200 | **50** |
| Different customers served per minute | 100 | **20** |

Block reasons: `MINUTE_LIMIT_EXCEEDED`, `DAILY_LIMIT_EXCEEDED`, `HIGH_TRAFFIC` (too many customers right now; a customer who is already active can continue).

If the traffic service is down, the gateway still lets requests through (`traffic.fail-open=true`). Set it to `false` to return 503 instead.

### Traffic endpoints

Through the gateway (needs a token; changing rules needs an **ADMIN** token):

| Method | URL | Who |
|---|---|---|
| GET | http://localhost:8000/gateway/traffic/status | any user |
| GET | http://localhost:8000/gateway/traffic/rules | any user |
| GET | http://localhost:8000/gateway/traffic/report | any user |
| GET | http://localhost:8000/gateway/traffic/customers/{username} | any user |
| GET | http://localhost:8000/gateway/traffic/try/{username} | any user |
| POST | http://localhost:8000/gateway/traffic/check `{"customerId":"ravi"}` | ADMIN |
| PUT | http://localhost:8000/gateway/traffic/rules/PEAK `{"perCustomerPerMinute":3,"perCustomerPerDay":30,"maxActiveCustomersPerMinute":10}` | ADMIN |
| PUT | http://localhost:8000/gateway/traffic/peak-days `{"days":["FRIDAY","SATURDAY","SUNDAY"]}` | ADMIN |
| POST | http://localhost:8000/gateway/traffic/special-dates `{"date":"2027-01-14"}` | ADMIN |
| DELETE | http://localhost:8000/gateway/traffic/special-dates/2027-01-14 | ADMIN |
| POST | http://localhost:8000/gateway/traffic/simulate `{"day":"SATURDAY"}` | ADMIN |
| DELETE | http://localhost:8000/gateway/traffic/simulate | ADMIN |
| POST | http://localhost:8000/gateway/traffic/reset | ADMIN |

Directly in the **browser** (no token, port 8006):
- http://localhost:8006/api/traffic/status
- http://localhost:8006/api/traffic/try/ravi (refresh 6+ times on a peak day → 429)
- http://localhost:8006/api/traffic/rules
- http://localhost:8006/api/traffic/report
- http://localhost:8006/api/traffic/customers/ravi
- http://localhost:8006/actuator/health

## All other endpoints

| Method | URL | Token |
|---|---|---|
| POST | http://localhost:8000/auth/register `{"username":"ravi","password":"1234","role":"USER"}` | public |
| POST | http://localhost:8000/auth/login `{"username":"ravi","password":"1234"}` → `token` | public |
| GET | http://localhost:8000/auth/profile | any |
| GET | http://localhost:8000/auth/validate | any |
| GET | http://localhost:8000/auth/admin/users | ADMIN |
| GET | http://localhost:8000/gateway/RESTAURANTSERVICE/restaurants | any |
| POST/PUT/DELETE | http://localhost:8000/gateway/RESTAURANTSERVICE/restaurants[/{id}] | ADMIN |
| GET / POST | http://localhost:8000/gateway/RESTAURANTSERVICE/menuitems | any / ADMIN |
| GET / POST | http://localhost:8000/gateway/ORDERSERVICE/orders | any |
| POST | http://localhost:8000/gateway/PAYMENTSERVICE/payments | any |

Send the token as a header: `Authorization: Bearer <token>`.

## End-to-end order workflow (new)

The business services now work together, so one complete flow runs from menu to delivery:

```
 Customer ──► GATEWAY (JWT + traffic check)
                 │
                 ├─► RESTAURANTSERVICE   restaurants + menu (validated: name, price > 0, restaurantId)
                 │
                 ├─► ORDERSERVICE ──(Eureka)──► RESTAURANTSERVICE  GET /api/menuitems/{id}
                 │      checks every item: exists? available? same restaurant?  -> real price -> total
                 │      saves the order with status PLACED
                 │
                 └─► PAYMENTSERVICE ──(Eureka)──► ORDERSERVICE  GET /api/orders/{id}
                        order exists? same user? not paid/cancelled? amount = order total?
                        saves the payment (once per order) ──► PUT /api/orders/{id}/status PAID

 Order tracking:  PLACED → PAID → PREPARING → OUT_FOR_DELIVERY → DELIVERED   (or CANCELLED)
```

| Rule | Result |
|---|---|
| Item does not exist | 404 |
| Item not available / belongs to another restaurant / quantity < 1 | 400 |
| Price sent by the client | ignored, the menu price is used |
| Payment amount is not the order total, or order of another user | 400 |
| Order already paid / second payment for an order | 409 |
| Restaurant or order service down | 503 |
| DELIVERED or CANCELLED order changed again | 409 |
| Order status changed by a USER through the gateway | 403 (ADMIN only) |

Services return the real HTTP status (200/400/404/409/503) together with the `code` field.

### New endpoints (through the gateway, token needed)

| Method | URL | Who |
|---|---|---|
| GET | http://localhost:8000/gateway/RESTAURANTSERVICE/restaurants/{id} | any |
| GET | http://localhost:8000/gateway/RESTAURANTSERVICE/restaurants/{id}/menu | any |
| GET | http://localhost:8000/gateway/RESTAURANTSERVICE/menuitems/{id} | any |
| POST | http://localhost:8000/gateway/ORDERSERVICE/orders `{"userId":1,"restaurantId":1,"items":[{"itemId":1,"quantity":2}]}` → `totalAmount`, `orderStatus` | any |
| GET | http://localhost:8000/gateway/ORDERSERVICE/orders/{id} | any |
| GET | http://localhost:8000/gateway/ORDERSERVICE/orders/user/{userId} | any |
| PUT | http://localhost:8000/gateway/ORDERSERVICE/orders/{id}/status `{"status":"PREPARING"}` | ADMIN |
| POST | http://localhost:8000/gateway/PAYMENTSERVICE/payments `{"orderId":1,"userId":1,"amount":160,"paymentMethod":"UPI"}` | any |
| GET | http://localhost:8000/gateway/PAYMENTSERVICE/payments/order/{orderId} | any |

`paymentMethod`: UPI (default), CARD, NETBANKING, CASH.

**Postman:** folder **5. End-to-end order workflow** runs the whole flow in order (22 requests). It saves `restaurantId`, `menuItemId` and `orderId` automatically.
Before folder 5, run folder 1 (Auth) so the tokens are saved.
The *Place order* / *Make payment* requests in folder 2 use fixed ids (1). Use folder 5 for the order → payment demo.

## Demo for the professor (Postman)

Import **`CraveDash-Review2.postman_collection.json`** (in this folder) into Postman. The login requests save the tokens automatically.

1. **Eureka**: open http://localhost:9000 and show all 6 services registered.
2. **JWT**: Register USER + ADMIN → Login USER → Login ADMIN. Show the `token`, `role` and `expiresInSeconds` fields.
3. **Protected endpoints**: *Restaurants without token* → **401**. *Restaurants (USER)* → **200**.
4. **Role-based access**: *Add restaurant as USER* → **403**. *Add restaurant as ADMIN* → **200**. *Admin: all users* as USER → 403, as ADMIN → 200.
5. **Error handling**: *Login wrong password* → 401. *Unknown service* → 503 JSON. *Invalid rule* → 400 with field errors.
6. **Traffic control**:
   - *Traffic status*: shows today's `dayType` (NORMAL/PEAK) and the active limits.
   - *Simulate SATURDAY* (ADMIN) so it is a peak day whatever the real date.
   - Send *Place order / All orders* 6 times quickly. Requests 1-5 return 200 and `X-RateLimit-Remaining` goes 4, 3, 2, 1, 0. Request 6 returns **429** with `"reason":"MINUTE_LIMIT_EXCEEDED"` and `Retry-After`.
   - *Simulate TUESDAY* → normal day: now 10 per minute are allowed.
   - *Report per day* shows total, allowed and blocked requests and unique customers for each day.
7. **Tests**: right-click a project → **Run As → JUnit Test** (or **Maven test**). The tests use an in-memory H2 database, so PostgreSQL and Eureka do not have to be running.

## Rubric checklist (what was already there + what was added)

**1. Microservice implementation, service discovery and configuration**
- Already there: Eureka server, 5 services registered, separate DB config per service.
- Added: new `trafficservice`. Limits, JWT secret, timeouts and fail-open are set in `application.properties`, and the JWT secret can be overridden with the `JWT_SECRET` env variable. Every service now has a `GlobalExceptionHandler` that returns JSON errors (400/404/405/500) instead of HTML pages. Health endpoints on the gateway and the traffic service.

**2. JWT authentication and security**
- Already there: token generation with 1-hour expiry.
- Added:
  - Token validation in the AuthService and the gateway.
  - `role` claim (USER/ADMIN) and role-based authorization (ADMIN for restaurant writes, traffic rules and `/auth/admin/users`).
  - Protected endpoints (`/auth/profile`, `/auth/validate`, all `/gateway/**`).
  - Expired → 401 "Token expired", invalid → 401, wrong role → 403, all as JSON.
  - BCrypt password hashing (old plain-text users can still log in), password never returned in responses, real HTTP 401/409/400 statuses.

**3. API gateway and service integration**
- Already there: gateway routing to every service via `DiscoveryClient`.
- Added:
  - Round-robin **load balancing** across instances, with **failover** to the next instance if one is down.
  - Connect/read timeouts.
  - The microservice's error status is passed on to the client.
  - 503 when a service is not registered or not reachable.
  - Secured routing (JWT filter).
  - Traffic filter (gateway → trafficservice call on every request).
  - Routes for `/auth/register`, `/auth/validate`, `/auth/admin/users` and `/gateway/traffic/**`.

**4. Testing, validation and demonstration**
- Added in every service: unit tests (Mockito), integration tests (`@SpringBootTest` + MockMvc + H2), positive and negative cases, and contract tests that check the JSON field names, all with JUnit 5 and AssertJ.
  - AuthService: JWT + login/roles/expiry.
  - Gateway: discovery, load balancing, failover, 401/403/429/503.
  - Traffic: limits, peak days, windows, validation.
  - Restaurant, order and payment: CRUD and error cases.
- Bean validation (`@Valid`) on the traffic API, input checks on registration.

## Notes

- `spring.jpa.hibernate.ddl-auto=update` adds the new `role` column to the `users` table automatically. Existing users get role USER.
- To demo without tokens, set `gateway.security.enabled=false` in the gateway's application.properties.
- Today's real day decides NORMAL/PEAK. Use *simulate* during the demo so the result is the same on any day.

## Rubric checklist – final review

**1. Complete project implementation and functionality**
- 7 microservices (Eureka, gateway, auth, restaurant, order, payment, traffic). Each business service has its own PostgreSQL tables (JPA).
- Complete workflow: restaurant + menu → order (real prices and total from RESTAURANTSERVICE) → payment (checked against ORDERSERVICE) → order PAID → tracking until DELIVERED.
- Service-to-service calls through Eureka: ORDERSERVICE → RESTAURANTSERVICE and PAYMENTSERVICE → ORDERSERVICE (`soa.client` package).

**2. New feature development and integration**
- Traffic control service (peak days, festival dates, per-customer limits, 429 + `Retry-After`). Integrated in the gateway filter for every `/gateway/**` request, with ADMIN endpoints, a report and tests (see *New task* above).

**3. Code quality, testing and validation**
- Bean Validation (`@Valid`, `@NotBlank`, `@Positive`, `@NotNull`) on restaurants, menu items and payments. Business rules checked in the services (quantity, availability, amount, duplicate payment, status changes).
- A `GlobalExceptionHandler` in every service returns JSON errors with field details. Responses use the correct HTTP status.
- New tests (the existing tests are unchanged):
  - `OrderWorkflowTest`, `PaymentWorkflowTest`: unit tests with the other service mocked (Mockito).
  - `OrderTrackingIntegrationTest`, `PaymentValidationIntegrationTest`, `MenuLookupIntegrationTest`: MockMvc + H2, each with its own database.
  - `RestaurantClientTest`, `OrderClientTest`: JSON contract tests between the services.
  - `GatewayNestedRoutesTest`, `OrderAdminRulesTest`: gateway routing and role rules.
- Run them: right-click a project → **Run As → Maven test** (or JUnit Test).

**4. Cloud deployment and infrastructure**
- Docker: a multi-stage `Dockerfile` in every service (Maven build → Java 21 runtime image).
- `docker-compose.yml`: PostgreSQL + all 7 services on one network, health check on the database, restart policies, settings passed as environment variables (database, Eureka, JWT secret, gateway routes).
- Terraform (`terraform/`): AWS EC2 server, security group (8000, 9000, 22), Elastic IP; the start-up script installs Docker, clones the repository and runs `docker compose up`.
- GitHub Actions (`.github/workflows/ci.yml`): runs all tests and builds the Docker images on every push.
- Step-by-step guide: [DEPLOYMENT.md](DEPLOYMENT.md).

**5. Technical demonstration, GitHub and individual viva**
- Demo script: Postman folders 1 → 2 → 5 → 3 (see above).
- Push the project to GitHub. The `.gitignore` files already exclude `target/` and the Eclipse `.metadata` folder.

### Individual contributions (fill in)

| Member | Part of the project |
|---|---|
| | AuthService: JWT, roles, BCrypt |
| | Gateway: routing, load balancing, failover, security filter |
| | Restaurant + order services, order workflow, tracking |
| | Payment service, payment checks, tests |
| | Traffic control service (new feature) |

