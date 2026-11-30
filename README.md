# CraveDash – Food Ordering Microservices

A food-ordering backend built from 7 Spring Boot microservices with service discovery, an API gateway, JWT security, PostgreSQL, a **traffic control** feature for peak days, and cloud deployment on AWS with Docker and Terraform.

| | |
|---|---|
| **Deployment URL (API gateway)** | http://13.203.183.253:8000 |
| **Eureka dashboard** | http://13.203.183.253:9000 |
| **Health check** | http://13.203.183.253:8000/actuator/health |
| **GitHub** | https://github.com/JayavarapuVarshini/Project.git |

> The deployment URL works only while the AWS server is running.

## Tech stack

| Area | Technology |
|---|---|
| Language / framework | Java 21, Spring Boot 4.1, Spring Web MVC, Spring Data JPA |
| Microservices | Spring Cloud Netflix Eureka (service discovery), custom API gateway |
| Security | JWT (JJWT), roles USER / ADMIN, BCrypt password hashing |
| Database | PostgreSQL (H2 in-memory for tests) |
| Validation | Jakarta Bean Validation, global exception handlers |
| Testing | JUnit 5, Mockito, MockMvc, H2 |
| DevOps | Docker (multi-stage builds), Docker Compose, Terraform, GitHub Actions |
| Cloud | AWS EC2, Security Group, Elastic IP |

## System architecture

```mermaid
flowchart LR
    Client["Client<br/>REST client / Postman"] -->|"HTTP :8000"| GW

    subgraph GWBOX["API Gateway"]
        GW["Gateway :8000<br/>1. JWT filter (401 / 403)<br/>2. Traffic filter (429)<br/>3. Routing + load balancing"]
    end

    GW -->|"/auth/**"| AUTH["AuthService :8004<br/>register, login, JWT"]
    GW -->|"RESTAURANTSERVICE"| REST["RestaurantService :8001<br/>restaurants, menu"]
    GW -->|"ORDERSERVICE"| ORDER["OrderService :8002<br/>orders, tracking"]
    GW -->|"PAYMENTSERVICE"| PAY["PaymentService :8005<br/>payments"]
    GW -.->|"is this customer within the limit?"| TRAFFIC["TrafficService :8006<br/>peak-day limits"]

    ORDER -->|"menu item price + availability"| REST
    PAY -->|"order check, then mark PAID"| ORDER

    EUREKA["Eureka Server :9000<br/>service registry"]
    GW -.->|register / discover| EUREKA
    AUTH -.-> EUREKA
    REST -.-> EUREKA
    ORDER -.-> EUREKA
    PAY -.-> EUREKA
    TRAFFIC -.-> EUREKA

    AUTH --> DB[("PostgreSQL<br/>database: project")]
    REST --> DB
    ORDER --> DB
    PAY --> DB
```

**How a request flows**
1. The client calls the gateway on port 8000. `/auth/login` and `/auth/register` are public; everything else needs `Authorization: Bearer <token>`.
2. The **JWT filter** validates the token and the role. A missing or invalid token returns **401**, and a USER calling an ADMIN action returns **403**.
3. The **traffic filter** asks TrafficService whether this customer is within the limit. Over the limit returns **429** with a `Retry-After` header, and the target service is never called.
4. The gateway finds the target service in **Eureka** and forwards the call, with round-robin load balancing and failover.
5. Services keep their data in PostgreSQL and call each other through Eureka.

### Order and payment workflow

```mermaid
sequenceDiagram
    participant U as Customer
    participant G as Gateway
    participant O as OrderService
    participant R as RestaurantService
    participant P as PaymentService

    U->>G: POST /gateway/ORDERSERVICE/orders
    G->>O: forward (JWT + traffic checked)
    O->>R: GET /api/menuitems/{id} (via Eureka)
    R-->>O: price, availability, restaurant
    O-->>U: 200 totalAmount, status PLACED

    U->>G: POST /gateway/PAYMENTSERVICE/payments
    G->>P: forward
    P->>O: GET /api/orders/{id} (via Eureka)
    O-->>P: user, total, status
    P->>P: user, amount and duplicate checks
    P->>O: PUT /api/orders/{id}/status (PAID)
    P-->>U: 200 payment successful, orderStatus PAID

    U->>G: PUT /gateway/ORDERSERVICE/orders/{id}/status (ADMIN)
    G->>O: PREPARING, OUT_FOR_DELIVERY, DELIVERED
```

Order status flow: `PLACED → PAID → PREPARING → OUT_FOR_DELIVERY → DELIVERED` (or `CANCELLED`).

### Cloud deployment architecture

```mermaid
flowchart TB
    Dev["Developer"] -->|git push| GH["GitHub repository"]
    Dev -->|terraform apply| TF["Terraform"]
    TF -->|creates| AWS

    subgraph AWS["AWS ap-south-1 (Mumbai)"]
        SG["Security Group<br/>ports 8000, 9000, 22"]
        EIP["Elastic IP<br/>13.203.183.253"]
        subgraph EC2["EC2 t3.medium (Ubuntu 24.04)"]
            subgraph DC["Docker Compose network"]
                GWc["gateway :8000"]
                EUc["eurekaserver :9000"]
                S1["auth / restaurant / order / payment / traffic"]
                PG[("postgres + volume pgdata")]
            end
        end
    end

    EC2 -->|start-up script: git clone| GH
    Internet["Internet users"] --> EIP --> SG --> GWc
    GWc --> S1 --> PG
```

Terraform creates the security group, the EC2 server and the Elastic IP. On first start the server installs Docker, clones this repository and runs `docker compose up`. Only the gateway (8000), Eureka (9000) and SSH (22) are open; the database is not exposed to the internet.

## Microservices

| Service | Port | Responsibility |
|---|---|---|
| `eurekaserver` | 9000 | Service registry and dashboard |
| `gateway` | 8000 | Single entry point: JWT security, traffic limit, routing, load balancing, failover |
| `AuthService` | 8004 | Register, login, JWT issuing, profile, user list |
| `restaurantservice` | 8001 | Restaurants and menu items |
| `orderservice` | 8002 | Orders, real prices and totals, status tracking, order history |
| `PaymentService` | 8005 | Payments checked against the order, marks the order PAID |
| `trafficservice` | 8006 | **New feature:** peak-day traffic control |

Database tables: `users`, `restaurant`, `menu_item`, `orders`, `orderitems`, `payments`.

## New feature: traffic control

The same customer gets fewer requests on busy days, so the system stays responsive.

- **Peak days** (default Friday to Sunday) and **special dates** (festivals) use stricter limits than normal days.
- Limits: requests per customer per minute, requests per customer per day, and maximum active customers per minute (`HIGH_TRAFFIC`).
- Every `/gateway/**` request passes through the gateway's traffic filter. The customer is the username in the JWT.
- Over the limit returns **429** with `Retry-After` and the headers `X-RateLimit-Limit`, `X-RateLimit-Remaining` and `X-Traffic-Day-Type`.
- ADMIN endpoints change the rules, peak days and special dates, simulate a day for demos, and reset the counters. A report shows total, allowed and blocked requests per day.
- Limits are set in `trafficservice/src/main/resources/application.properties`; changes made through the API last until the service restarts.

## API reference (all calls go through the gateway)

Base URL: `http://localhost:8000` locally, or the deployment URL above. Requests with a body need `Content-Type: application/json`. Requests with a token need `Authorization: Bearer <token>`.

### Authentication
| Method | Endpoint | Access |
|---|---|---|
| POST | `/auth/register` `{"username","password","role"}` | public |
| POST | `/auth/login` `{"username","password"}` → `token` | public |
| GET | `/auth/profile` | token |
| GET | `/auth/validate` | token |
| GET | `/auth/admin/users` | ADMIN |

### Restaurants and menu
| Method | Endpoint | Access |
|---|---|---|
| GET | `/gateway/RESTAURANTSERVICE/restaurants` | token |
| GET | `/gateway/RESTAURANTSERVICE/restaurants/{id}` | token |
| GET | `/gateway/RESTAURANTSERVICE/restaurants/{id}/menu` | token |
| POST | `/gateway/RESTAURANTSERVICE/restaurants` `{"name","location"}` | ADMIN |
| PUT | `/gateway/RESTAURANTSERVICE/restaurants/{id}` | ADMIN |
| DELETE | `/gateway/RESTAURANTSERVICE/restaurants/{id}` | ADMIN |
| GET | `/gateway/RESTAURANTSERVICE/menuitems` and `/menuitems/{id}` | token |
| POST | `/gateway/RESTAURANTSERVICE/menuitems` `{"name","price","restaurantId","available"}` | ADMIN |

### Orders
| Method | Endpoint | Access |
|---|---|---|
| POST | `/gateway/ORDERSERVICE/orders` `{"userId","restaurantId","items":[{"itemId","quantity"}]}` | token |
| GET | `/gateway/ORDERSERVICE/orders` | token |
| GET | `/gateway/ORDERSERVICE/orders/{id}` | token |
| GET | `/gateway/ORDERSERVICE/orders/user/{userId}` | token |
| PUT | `/gateway/ORDERSERVICE/orders/{id}/status` `{"status":"PREPARING"}` | ADMIN |

### Payments
| Method | Endpoint | Access |
|---|---|---|
| POST | `/gateway/PAYMENTSERVICE/payments` `{"orderId","userId","amount","paymentMethod"}` | token |
| GET | `/gateway/PAYMENTSERVICE/payments/order/{orderId}` | token |

`paymentMethod`: `UPI` (default), `CARD`, `NETBANKING`, `CASH`.

### Traffic control
| Method | Endpoint | Access |
|---|---|---|
| GET | `/gateway/traffic/status`, `/rules`, `/report`, `/customers/{name}`, `/try/{name}` | token |
| PUT | `/gateway/traffic/rules/{NORMAL\|PEAK}` | ADMIN |
| PUT | `/gateway/traffic/peak-days` | ADMIN |
| POST / DELETE | `/gateway/traffic/special-dates` | ADMIN |
| POST / DELETE | `/gateway/traffic/simulate` | ADMIN |
| POST | `/gateway/traffic/reset` | ADMIN |

### Business rules and error codes
| Situation | Result |
|---|---|
| Missing or invalid token | 401 |
| USER calls an ADMIN action | 403 |
| Validation fails (empty name, price ≤ 0, amount ≤ 0, missing id) | 400 with `fields` |
| Menu item or order not found | 404 |
| Item not available, wrong restaurant, quantity < 1 | 400 |
| Price sent by the client | ignored; the menu price is used |
| Payment amount is not the order total, or order of another user | 400 |
| Order already paid, or changing a delivered / cancelled order | 409 |
| Restaurant or order service not reachable | 503 |
| Traffic limit exceeded | 429 |

## Project structure

```
├── eurekaserver/        service registry
├── gateway/             API gateway, JWT filter, traffic filter
├── AuthService/         users, login, JWT
├── restaurantservice/   restaurants, menu items
├── orderservice/        orders, tracking, RestaurantClient
├── PaymentService/      payments, OrderClient
├── trafficservice/      peak-day traffic control
├── terraform/           AWS infrastructure as code
├── .github/workflows/   CI: tests + Docker build
├── docker-compose.yml   PostgreSQL + all 7 services
├── .env.example         database password and JWT secret for Docker
├── DEPLOYMENT.md        deployment guide
└── CraveDash-Review2.postman_collection.json
```

## Run locally

### Option 1: Eclipse
1. Install JDK 21 or newer and PostgreSQL; create a database named `project`.
2. **File → Import → Maven → Existing Maven Projects**, select the folder with the 7 services, then **Maven → Update Project** (Force Update).
3. Run each `...Application.java` as **Spring Boot App**, in this order: `eurekaserver` → `AuthService`, `restaurantservice`, `orderservice`, `PaymentService`, `trafficservice` → `gateway`.
4. Open http://localhost:9000: all 6 services must be UP.

### Option 2: Docker
```
copy .env.example .env        (Linux/Mac: cp .env.example .env)
docker compose up -d --build
```
Wait 2–3 minutes, then open http://localhost:9000. Stop with `docker compose down` (add `-v` to also delete the database data).

### Environment variables
| Variable | Used for | Default (Eclipse) |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Database connection | local PostgreSQL |
| `EUREKA_URL` | Eureka address | `http://localhost:9000/eureka/` |
| `EUREKA_PREFER_IP` | Register with container IP (Docker) | `false` |
| `JWT_SECRET` | JWT signing key, shared by AuthService and gateway (32+ characters) | development value |
| `AUTH_SERVICE_URL`, `ORDER_SERVICE_URL`, `RESTAURANT_SERVICE_URL` | Fixed gateway routes | localhost ports |

## Deploy to AWS (Terraform)
1. Push this repository to GitHub as a **public** repository.
2. Install the AWS CLI and Terraform, then run `aws configure` with region `ap-south-1`.
3. Create the settings file and deploy:
   ```
   cd terraform
   copy terraform.tfvars.example terraform.tfvars
   notepad terraform.tfvars        (set repo_url, postgres_password, jwt_secret)
   terraform init
   terraform apply
   ```
4. Terraform prints `gateway_url` and `eureka_dashboard_url`. The first build on the server takes about 20–25 minutes.
5. To stop the charges when finished: `terraform destroy`.

See [DEPLOYMENT.md](DEPLOYMENT.md) for the full step-by-step guide.

## Testing

Run in Eclipse with **Run As → Maven test**, or `mvn test` in each service folder.

| Type | Examples |
|---|---|
| Unit tests (Mockito) | `OrderWorkflowTest`, `PaymentWorkflowTest`, traffic rules and filter tests |
| Integration tests (MockMvc + H2) | `OrderTrackingIntegrationTest`, `PaymentValidationIntegrationTest`, `MenuLookupIntegrationTest`, controller tests per service |
| Contract tests | `RestaurantClientTest`, `OrderClientTest` (JSON between services) |
| Gateway tests | `GatewayNestedRoutesTest`, `OrderAdminRulesTest`, JWT filter tests |

GitHub Actions (`.github/workflows/ci.yml`) runs all tests and builds the Docker images on every push.

## Demo

1. Import `CraveDash-Review2.postman_collection.json` into Postman (or use the endpoint list in a REST client).
2. Run: register and login → restaurant and menu → place order → pay → order tracking → traffic control (simulate SATURDAY, send a request 4 times to get **429**).
3. Show Eureka with 6 services UP, and the same flow on the deployment URL.

## Team contributions

| Member | Contribution |
|---|---|
| _Name 1_ | AuthService: JWT, roles, BCrypt |
| _Name 2_ | Gateway: routing, load balancing, failover, security filter |
| _Name 3_ | Restaurant, order and payment services, order workflow |
| _Name 4_ | Traffic control service (new feature) |
| _Name 5_ | Docker, Terraform, AWS deployment, CI, tests |
