DELIVERED.
- Service-to-service calls through Eureka: ORDERSERVICE → RESTAURANTSERVICE and PAYMENTSERVICE → ORDERSERVICE (`soa.client` package).

2. New feature development and integration
- Traffic control service (peak days, festival dates, per-customer limits, 429 + Retry-After`). Integrated in the gateway filter for every `/gateway/** request, with ADMIN endpoints, a report and tests (see *New task* above).

3. Code quality, testing and validation
- Bean Validation (`@Valid`, @NotBlank, @Positive, `@NotNull`) on restaurants, menu items and payments. Business rules checked in the services (quantity, availability, amount, duplicate payment, status changes).
- A GlobalExceptionHandler in every service returns JSON errors with field details. Responses use the correct HTTP status.
- New tests (the existing tests are unchanged):
  - OrderWorkflowTest, PaymentWorkflowTest: unit tests with the other service mocked (Mockito).
  - OrderTrackingIntegrationTest, PaymentValidationIntegrationTest, MenuLookupIntegrationTest: MockMvc + H2, each with its own database.
  - RestaurantClientTest, OrderClientTest: JSON contract tests between the services.
  - GatewayNestedRoutesTest, OrderAdminRulesTest: gateway routing and role rules.
- Run them: right-click a project → Run As → Maven test (or JUnit Test).

4. Cloud deployment and infrastructure
- Docker: a multi-stage Dockerfile in every service (Maven build → Java 21 runtime image).
- docker-compose.yml: PostgreSQL + all 7 services on one network, health check on the database, restart policies, settings passed as environment variables (database, Eureka, JWT secret, gateway routes).
- Terraform (`terraform/`): AWS EC2 server, security group (8000, 9000, 22), Elastic IP; the start-up script installs Docker, clones the repository and runs docker compose up.
- GitHub Actions (`.github/workflows/ci.yml`): runs all tests and builds the Docker images on every push.
- Step-by-step guide: DEPLOYMENT.md.

5. Technical demonstration, GitHub and individual viva
- Demo script: Postman folders 1 → 2 → 5 → 3 (see above).
- Push the project to GitHub. The .gitignore files already exclude target/ and the Eclipse .metadata folder.

### Individual contributions (fill in)

| Member | Part of the project |
|---|---|
| | AuthService: JWT, roles, BCrypt |
| | Gateway: routing, load balancing, failover, security filter |
| | Restaurant + order services, order workflow, tracking |
| | Payment service, payment checks, tests |
| | Traffic control service (new feature) |
