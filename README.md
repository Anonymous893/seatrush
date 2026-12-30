# SeatRush

[![CI](https://github.com/Anonymous893/seatrush/actions/workflows/ci.yml/badge.svg)](https://github.com/Anonymous893/seatrush/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-1b2a9c)
![Spring Boot 4.1](https://img.shields.io/badge/Spring_Boot-4.1-0b7a4b)
![React 19](https://img.shields.io/badge/React-19-3f5bf0)

An event ticketing platform where many people fight over the same seats and each seat is sold exactly once.
Pick seats on a live map, pay, and get QR tickets by email. Organizers create events, watch sales and check guests in.

![Seat map](docs/images/seat-map.png)

| Browse | Organizer dashboard |
|---|---|
| ![Browse events](docs/images/browse.png) | ![Sales dashboard](docs/images/dashboard.png) |

## Run it

You need Docker with about 8 GB of memory. Nothing else, and no accounts or keys.

```bash
docker compose up --build
```

The first build takes several minutes. Then open:

| What | Where | Sign in |
|---|---|---|
| **The app** | http://localhost:3000 | `alice` buys, `olivia` organizes, `admin` does both. Password: `password` |
| Ticket emails | http://localhost:8025 | |
| Metrics dashboard | http://localhost:3001 | |
| API docs | http://localhost:8082/swagger-ui.html (8081 to 8084) | |
| Keycloak | http://localhost:8180 | `admin` / `admin` |

Open the same event in two windows and hold a seat in one of them. It turns gray in the other straight away.

### Just the frontend

Demo mode answers every request in the browser with Mock Service Worker, including a crowd of simulated buyers.
It is what you host when you do not want to host a backend.

```bash
cd frontend && npm install && npm run dev:demo
```

To put it online for free, import the repo in Vercel or Netlify and set the root directory to `frontend`. For GitHub
Pages, turn on **Settings > Pages > Source: GitHub Actions** and run the *Demo site* workflow.

## How it works

```mermaid
flowchart LR
  web[React app] -->|REST and WebSocket| gw[Gateway<br/>JWT, rate limits]
  web -->|OIDC with PKCE| kc[Keycloak]
  gw --> ev[Event service]
  gw --> bk[Booking service]
  gw --> pay[Payment service]
  pay -->|what is owed?| bk
  pay <--> stripe[Stripe<br/>or simulator]
  ev & bk & pay <--> kafka{{Kafka}}
  kafka --> nt[Notification service]
  nt --> mail[Email with QR codes]
  ev --> s3[(S3)]
  ev & bk --> redis[(Redis)]
  ev & bk & pay & nt --> pg[(PostgreSQL<br/>one database each)]
```

### Selling a seat once

A hold passes three guards, cheapest first:

1. **Redis lock.** A Lua script locks all the requested seats or none of them. Most of a rush is turned away here,
   in one round trip and without touching Postgres.
2. **Optimistic locking.** Each seat row has a version. Two transactions that both read `AVAILABLE` cannot both
   write `HELD`.
3. **A partial unique index** on live booking lines. Postgres refuses a second one, whatever the code does.

Redis is an optimization and not the source of truth. If it goes down, booking continues on guards 2 and 3.
[`ConcurrentHoldWithoutRedisTest`](services/booking-service/src/test/java/com/seatrush/bookings/ConcurrentHoldWithoutRedisTest.java)
runs the same 200-buyer rush with the lock turned off to prove it.

### Paying, as a saga

```mermaid
sequenceDiagram
  participant B as Buyer
  participant BK as Booking
  participant P as Payment
  participant N as Notification
  B->>BK: hold seats (8 minutes)
  B->>P: pay
  P->>BK: what does this booking cost?
  P-->>BK: PaymentSucceeded
  alt hold is still active
    BK-->>N: BookingConfirmed
    N->>B: email with QR tickets
  else hold ran out first
    BK-->>P: RefundRequested
    P->>B: refund
  end
```

- **Transactional outbox:** a message is saved in the same transaction as the change it describes, then relayed to
  Kafka. A crash cannot lose it.
- **Idempotent consumers:** each message id is recorded with its effect, so a redelivery changes nothing.
- **Idempotency keys** on holds and payments make retries and double clicks safe.
- **Dead-letter topics** take messages that still fail after four retries.

### Live seat map

Each change is published to Redis after its transaction commits. Every booking-service replica passes it on to its own
WebSocket clients, so it does not matter which replica a browser is connected to.

## Load test

`loadtest/seat-rush.js` sends 1,000 simultaneous buyers after the same 50 seats, five attempts each. Afterwards it
asks the API who holds what, and fails if any seat was sold twice.

```bash
RATE_LIMIT_PER_SECOND=5000 RATE_LIMIT_BURST=10000 docker compose up -d gateway
docker compose run --rm k6
```

Measured on a 4-core machine that also ran the load generator, the databases and Kafka. Numbers are from warmed-up
runs, because the first run after a start is two to three times slower while the JVMs compile.

| | With the Redis lock | Lock off, database only |
|---|---|---|
| Attempts | 5,000 | 5,000 |
| Seats sold twice | **0** | **0** |
| Failed requests | 0 | 0 |
| p95 hold time | 2.7 s | 6.0 s |
| Attempts that reached Postgres | 50 | 5,000 |

With the lock on, 99% of attempts never touch the database. To reproduce the second column, start booking-service with
`REDIS_LOCK_ENABLED=false`.

![Grafana during the load test](docs/images/grafana.png)

## Tests

| | Run | Covers |
|---|---|---|
| Services | `cd services && mvn verify` | Concurrency, saga, idempotency, security and the Stripe webhook, on real Postgres, Redis and Kafka through Testcontainers |
| Frontend units | `cd frontend && npm test` | Seat geometry and best-seat search |
| Browser | `cd frontend && npm run e2e` | Buying, declines, check-in, keyboard use and event creation, on desktop and phone sizes. Run `npx playwright install chromium` once first |

## Stripe

Payments are simulated by default. To use Stripe's free test mode, copy `.env.example` to `.env`, add your test key, and
run `stripe listen --forward-to localhost:8080/api/payments/webhooks/stripe`. The buyer then pays on Stripe Checkout.

## Deploying

- **Kubernetes on your laptop:** see [docs/kubernetes.md](docs/kubernetes.md).
- **AWS:** `infra/terraform` describes ECS Fargate, RDS, ElastiCache, MSK, S3 and a load balancer. It passes
  `terraform validate` but has never been applied. Applying it costs real money every hour, mostly for MSK and RDS.

## Layout

```
frontend/              React 19, TypeScript, Vite, TanStack Query, Tailwind
  src/demo/            The in-browser backend for demo mode
services/
  common/              Security, outbox, inbox and error format shared by the services
  gateway/             Spring Cloud Gateway
  event-service/       Catalog, search, venues, images
  booking-service/     Seats, holds, tickets, check-in, sales reports, live updates
  payment-service/     Stripe and the simulator
  notification-service/ Ticket emails
infra/                 Keycloak realm, Grafana, Prometheus, Kubernetes, Terraform
loadtest/              k6
```

## Known limits

- The passwords in this repo are for local use only.
- Outbox messages are normally sent in order, but a retry can reorder them. Consumers do not depend on order.
- The demo's sales history is made up by a seeder.
