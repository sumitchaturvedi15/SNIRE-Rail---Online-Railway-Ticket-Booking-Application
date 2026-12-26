# SNIRE Railway Booking — Deployment & Desktop Run Guide

All secrets (MySQL password, JWT signing secret, Razorpay credentials, RabbitMQ credentials) have been removed from tracked source files and moved to environment variables.

> Never commit `.env` or paste real secrets into `application.properties` or `environment*.ts`.

---

## 1. Run Locally on Your Windows Desktop

### Prerequisites
- **Java JDK 17** (each backend service already includes `mvnw.cmd`, so global Maven is optional):
  ```powershell
  winget install EclipseAdoptium.Temurin.17.JDK
  ```
  Close and reopen PowerShell after installing so `java` is on your `PATH`.
- **MySQL 8.0** running on port `3306` (`MySQL80` service is already detected on your PC).
- **Node.js 22.22.3+ (or 24 LTS)** — Angular CLI 22 requires at least `v22.22.3`. This PC currently has `v22.14.0`, so upgrade Node before starting the UI:
  ```powershell
  winget install OpenJS.NodeJS.LTS
  ```
- **RabbitMQ** (optional locally — services start cleanly without it and synchronous Feign calls handle booking confirmation).

### Steps
1. Verify `.env` exists in the project root (if missing, copy `.env.example` to `.env` and fill in `DB_PASSWORD`, `JWT_SECRET`, and optional `RAZORPAY_KEY` / `RAZORPAY_SECRET`).
2. Start the entire stack with one command from the project root:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\start-snire.ps1
   ```
   This script automatically:
   - Loads `.env` into each launched service process
   - Detects JDK 17
   - Starts `Eureka` (`8761`) first and waits until it listens
   - Launches all 5 microservices (`8081`, `8083`, `8084`, `8085`, `8086`) + `ServiceApiGateway` (`8080`)
   - Installs `railway-booking-ui/node_modules` if missing and launches Angular on `http://localhost:4200`
3. Open:
   - **Frontend:** http://localhost:4200
   - **API Gateway Swagger:** http://localhost:8080/swagger-ui.html
   - **Eureka Dashboard:** http://localhost:8761

---

## 2. Push Cleanly to a New GitHub Repository

Before pushing to a new repo, make sure the old initial commit (which contained the old hardcoded values) is **not** carried over, and verify `.env` is ignored:

```powershell
git check-ignore -v .env
```

To push a fresh, secret-free history to your new repository:
```powershell
# Back up or remove the old .git history, then create a fresh repo
Remove-Item -Recurse -Force .git
git init
git add .
git status   # Confirm .env is NOT listed!
git commit -m "Initial commit: deployment-ready SNIRE Railway Booking"
git branch -M main
git remote add origin https://github.com/<your-username>/<new-repo-name>.git
git push -u origin main
```

---

## 3. Deploy Option A — Single VPS with Docker Compose (Simplest & Best Value)

Recommended server: Ubuntu 22.04/24.04 VPS with **4 GB+ RAM** (6–8 GB comfortable) and Docker + Docker Compose installed (Oracle Cloud Always Free, Hetzner, DigitalOcean, AWS EC2, etc.).

1. Clone your **new** GitHub repository onto the VPS.
2. Create `.env` from `.env.example`:
   ```bash
   cp .env.example .env
   nano .env
   ```
   Set strong values for:
   - `DB_PASSWORD` (new random password, NOT your local password)
   - `RABBITMQ_PASS` (new random password)
   - `JWT_SECRET` (generate with `openssl rand -hex 32`)
   - `RAZORPAY_KEY` and `RAZORPAY_SECRET` (never hardcode in frontend!)
   - `CORS_ALLOWED_ORIGINS=https://your-domain.com`
   - `GATEWAY_PUBLIC_URL=https://your-domain.com/api`
   - Keep `RAZORPAY_VERIFY_SIGNATURE=true`, `PAYMENT_ALLOW_MOCK_FALLBACK=false`, `TATKAL_ALLOW_DEMO_BYPASS=false`, `ENABLE_DEMO_PAYMENTS=false`, `SWAGGER_ENABLED=false`
3. Start everything:
   ```bash
   docker compose up -d --build
   ```
   - `mysql`, `rabbitmq`, `eureka`, and all 5 microservices run **privately** on `snire-net` (never exposed to the internet).
   - `frontend` (Nginx) serves the Angular app on port `80` and reverse-proxies `/api/*` straight to `http://api-gateway:8080/`.
4. Add HTTPS with a reverse proxy such as Caddy or Nginx + Certbot in front of port `80`.

---

## 4. Deploy Option B — Vercel (Frontend) + Railway (Backend) + CloudAMQP (RabbitMQ)

Vercel only hosts static/serverless frontends, so deploy the 7 Spring Boot services and MySQL on **Railway** (or another container host) and RabbitMQ on **CloudAMQP**.

### Backend (Railway)
1. Add a **MySQL** service in Railway and create the 5 schemas from `docker/mysql/init/01-create-databases.sql` (or override each service's `*_DB_URL` to point to a single managed MySQL DB).
2. Create a free **CloudAMQP** RabbitMQ instance and copy its host, port, username, and password.
3. Add 7 services from your new GitHub repo, setting each **Root Directory** to its folder (each already contains a `Dockerfile`):
   - `RailwayBookingApplication/RailwayBookingApplication/Eureka`
   - `RailwayBookingApplication/RailwayBookingApplication/UserService`
   - `RailwayBookingApplication/RailwayBookingApplication/TrainService`
   - `RailwayBookingApplication/RailwayBookingApplication/ReservationService`
   - `RailwayBookingApplication/RailwayBookingApplication/PaymentService`
   - `RailwayBookingApplication/RailwayBookingApplication/TatkalService`
   - `RailwayBookingApplication/RailwayBookingApplication/ServiceApiGateway`
4. Set environment variables in Railway:
   - Shared across services: `JWT_SECRET`, `CORS_ALLOWED_ORIGINS=https://<your-vercel-app>.vercel.app`, `EUREKA_URL=http://eureka.railway.internal:8761/eureka`, `EUREKA_PREFER_IP=false`, `SWAGGER_ENABLED=false`
   - Per service: `EUREKA_HOSTNAME=<railway-private-domain>` (e.g., `user-service.railway.internal`)
   - DB services: `DB_HOST`, `DB_PORT`, `DB_USERNAME`, `DB_PASSWORD`, `DB_USE_SSL` (or per-service `USER_DB_URL`, `TRAIN_DB_URL`, etc.)
   - RabbitMQ services (`Train`, `Reservation`, `Payment`, `Tatkal`): `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASS`
   - Inter-service URLs: `USER_SERVICE_URL`, `TRAIN_SERVICE_URL`, `RESERVATION_SERVICE_URL`, `PAYMENT_SERVICE_URL`, `TATKAL_SERVICE_URL` (use Railway private internal URLs + ports)
   - `PaymentService`: `RAZORPAY_KEY`, `RAZORPAY_SECRET`, `RAZORPAY_VERIFY_SIGNATURE=true`, `PAYMENT_ALLOW_MOCK_FALLBACK=false`
   - `TatkalService`: `TATKAL_ALLOW_DEMO_BYPASS=false`
5. Generate a **public domain ONLY for `ServiceApiGateway`** (`https://<gateway>.up.railway.app`). Keep Eureka, MySQL, and all 5 microservices private.

### Frontend (Vercel)
1. Import your new GitHub repo into Vercel.
2. Set **Root Directory** to `railway-booking-ui`.
3. `vercel.json` is already configured (`npm run build:prod`, output `dist/railway-booking-ui/browser`, SPA fallback, security headers).
4. Add Environment Variables in Vercel:
   - `API_GATEWAY_URL=https://<gateway>.up.railway.app`
   - `ENABLE_DEMO_PAYMENTS=false`
   - *(Optional)* `RAZORPAY_KEY_ID` — normally unnecessary because `PaymentService` dynamically returns the public `keyId` inside `/payment/create-order`.
5. Deploy!

---

## 5. Production Payment Checklist (Before Live Razorpay Keys)
- Confirm `RAZORPAY_VERIFY_SIGNATURE=true`
- Confirm `PAYMENT_ALLOW_MOCK_FALLBACK=false`
- Confirm `TATKAL_ALLOW_DEMO_BYPASS=false`
- Confirm `ENABLE_DEMO_PAYMENTS=false`
- Rotate any Razorpay keys that were ever committed or shared previously
- Note: `PaymentService` returns only the **public** Razorpay Key ID to the frontend; the Key Secret never leaves `PaymentService`
