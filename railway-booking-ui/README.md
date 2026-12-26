# BookOnGo — Smart Railway Booking & Reservation System

BookOnGo is a modern, enterprise-grade Railway Ticket Reservation & Fleet Management platform built with a Spring Boot Microservices architecture backend and an Angular 19+ standalone component frontend.

---

## Architecture Overview

```
                      +-----------------------------+
                      |   Angular UI (BookOnGo)     |
                      |   http://localhost:4200     |
                      +--------------+--------------+
                                     |
                                     v
                      +-----------------------------+
                      |   Service API Gateway       |
                      |   http://localhost:8080     |
                      +--------------+--------------+
                                     |
    +---------------+----------------+---------------+---------------+
    |               |                |               |               |
    v               v                v               v               v
+--------+     +--------+       +--------+      +-----------+   +---------+
|  Auth  |     |  User  |       | Train  |      |Reservation|   | Payment |
|:8081   |     |:8082   |       |:8083   |      |:8084      |   |:8085    |
+--------+     +--------+       +--------+      +-----------+   +---------+
    ^               ^                ^               ^               ^
    |               |                |               |               |
    +---------------+----------------+---------------+---------------+
                                     |
                      +--------------+--------------+
                      |  Eureka Discovery Server    |
                      |  http://localhost:8761      |
                      +-----------------------------+
```

---

## Microservices Breakdown

| Service | Port | Description |
|---|---|---|
| **Eureka Discovery Server** | `8761` | Service Registry & Health Monitoring |
| **ServiceApiGateway** | `8080` | Reverse Proxy, JWT Verification & Route Forwarding |
| **AuthService** | `8081` | Authentication & JWT Issuance |
| **UserService** | `8082` | User Profiles & RBAC (USER / ADMIN) |
| **TrainService** | `8083` | Train Schedules, Route Search & Seat Inventory |
| **ReservationService** | `8084` | PNR Generation, Booking & Seat Rollbacks |
| **PaymentService** | `8085` | Razorpay Order Creation & Payment Verification |
| **Angular Web UI** | `4200` | BookOnGo Responsive Single Page Application |

---

## Features

### Passenger (USER)
- **Fast Train Discovery:** Search trains by source, destination, or train number.
- **Instant Booking:** Select seats, enter passenger names, calculate fares.
- **Private PNR Tracking:** Strictly view and track only your own reservations and PNRs.
- **Boarding E-Ticket:** View and print high-quality boarding e-tickets.
- **Secure Online Payment:** Razorpay integration with instant test payment mode.
- **Cancellation & Seat Rollback:** Cancel tickets with real-time seat inventory restoration.

### Administrator (ADMIN)
- **Executive Dashboard:** Fleet seat metrics, pending approvals, and low-capacity alerts.
- **Fleet Management:** Add, update, search, and delete trains and fare structures.
- **Fleet-Wide Reservation Oversight:** View all PNRs across all passengers, confirm bookings manually.
- **User Directory:** View registered passenger and admin profiles.

---

## Quick Start

1. Start Eureka Server (`8761`).
2. Start downstream microservices (`AuthService`, `UserService`, `TrainService`, `ReservationService`, `PaymentService`).
3. Start `ServiceApiGateway` (`8080`).
4. Start the frontend:
   ```bash
   npm install
   npm start
   ```
5. Open `http://localhost:4200` in your browser.
