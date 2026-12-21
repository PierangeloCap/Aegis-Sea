# Aegis-Sea — Naval Tactical Command & Control (C2) Platform

[![Aegis-Sea CI/CD](https://github.com/PierangeloCap/Aegis-Sea/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/PierangeloCap/Aegis-Sea/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21%20LTS-orange?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?logo=springboot)
![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2025.1-6DB33F?logo=spring)
![Angular](https://img.shields.io/badge/Angular-22-DD0031?logo=angular)
![PostGIS](https://img.shields.io/badge/PostGIS-16--3.4-336791?logo=postgresql)
![Docker](https://img.shields.io/badge/Docker%20Compose-9%20Containers-2496ED?logo=docker)
![Tests](https://img.shields.io/badge/Automated%20Tests-85%20Passing-brightgreen)

**Aegis-Sea** is a cloud-native, microservices-based **Naval Tactical Command & Control (C2)** platform for real-time maritime surveillance in the Central Mediterranean.

It combines **PostGIS spatial geofencing** (`ST_Contains`), **WebSocket STOMP** live telemetry, **stateless JWT + RBAC** perimeter security via **Spring Cloud Gateway (WebFlux)**, tactical **interception & SAR mission management**, and an **immutable append-only audit ledger** — orchestrated in a single command with **Docker Compose (9 containers)** and verified continuously via **GitHub Actions CI/CD**.

---

## Architecture Overview

```mermaid
flowchart TB
    Browser["Browser (Operator / Commander / Super Admin)"]

    subgraph Edge["Public Edge (Docker Host Ports)"]
        FE["frontend\nAngular 22 SPA + Nginx\n:80"]
        GW["api-gateway\nSpring Cloud Gateway WebFlux\nJWT + Anti-Spoofing + RBAC\n:8080"]
    end

    subgraph PrivateNet["Private Docker Network (aegis-net) — No Host Ports Exposed"]
        AUTH["auth-service\nBCrypt + JWT Issuer\n:8081"]
        VESSEL["vessel-service\nAIS Simulator + PostGIS + STOMP\n:8082"]
        MISSION["mission-service\nAssets + Interception State Machine\n:8083"]
        AUDIT["audit-service\nImmutable Append-Only Ledger\n:8084"]
    end

    subgraph Data["Database-per-Service Layer"]
        AUTHDB[("auth-db\nPostgreSQL 16")]
        VESSELDB[("vessel-db\nPostGIS 16-3.4")]
        OPSDB[("ops-db\nPostgreSQL 16")]
    end

    Browser -->|"HTTP / WS :80"| FE
    FE -->|"Proxy /api, /ws, /actuator/health"| GW
    GW -->|"/api/auth/**"| AUTH
    GW -->|"/api/vessels/**, /api/zones, /api/demo/**, /ws"| VESSEL
    GW -->|"/api/missions/**, /api/assets"| MISSION
    GW -->|"/api/audit/**"| AUDIT

    AUTH --> AUTHDB
    VESSEL --> VESSELDB
    MISSION --> OPSDB
    AUDIT --> OPSDB
```

---

## Microservices & Tech Stack

| Service               | Tech Stack                                                            | Internal Port   | Database                     | Core Responsibilities                                                                                                                                       | CI Tests             |
| --------------------- | --------------------------------------------------------------------- | --------------- | ---------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------- |
| **`frontend`**        | Angular 22 (zoneless, Signals), Leaflet, `@stomp/stompjs`, Nginx 1.27 | `80` (public)   | —                            | Dark tactical C2 map, live STOMP telemetry, animated asset interception overlay, Demo Director panel, Missions & Audit UI                                   | Prod build           |
| **`api-gateway`**     | Spring Boot 4.1.2, Spring Cloud 2025.1 (WebFlux/Netty), JJWT 0.12.5   | `8080` (public) | —                            | Single API entry point, stateless HMAC-SHA256 JWT validation, `X-User-*` anti-spoofing, centralized RBAC, WebSocket proxy                                   | **16**               |
| **`auth-service`**    | Spring Boot 4.1.2, Spring Security, JPA, BCrypt, JJWT                 | `8081`          | `auth_db` (Postgres 16)      | User registration, login, BCrypt password hashing, JWT issuance with role claims                                                                            | **16**               |
| **`vessel-service`**  | Spring Boot 4.1.2, Hibernate Spatial, JTS, WebSocket STOMP            | `8082`          | `vessel_db` (PostGIS 16-3.4) | Real-time AIS vessel simulator (`@Scheduled`), PostGIS `ST_Contains` geofencing, 3 restricted zones, Demo scenarios & vessel resolution                     | **16** _(+1 opt-in)_ |
| **`mission-service`** | Spring Boot 4.1.2, Spring Data JPA, `@EntityGraph`                    | `8083`          | `ops_db` (Postgres 16)       | 6 tactical assets (drones, helicopters, patrol vessels, frigate), atomic dispatch, mission state machine (`AUTHORIZED → IN_PROGRESS → COMPLETED/ABORTED`)   | **20**               |
| **`audit-service`**   | Spring Boot 4.1.2, Spring Data JPA (`@Immutable`)                     | `8084`          | `ops_db` (Postgres 16)       | Strictly append-only UTC audit ledger enforced at entity, repository (`Repository` interface without `delete*`), and HTTP (`405 Method Not Allowed`) layers | **17**               |

**Total Automated Test Suite:** **85 CI-ready tests** (JUnit 5, Mockito, `@WebMvcTest`, WebFlux reactive tests, H2 PostgreSQL compatibility mode).

---

## Security & RBAC Matrix

Authentication is fully **stateless**: `auth-service` issues signed HMAC-SHA256 JWTs (`userId`, `sub`, `role`, `fullName`), and `api-gateway` validates every request in `JwtAuthGlobalFilter`:

1. Strips any client-supplied `X-User-*` headers (**anti-spoofing**).
2. Validates JWT signature and expiration without hitting the database.
3. Enforces role-based authorization before forwarding trusted `X-User-*` headers to internal services (which re-verify roles for defense-in-depth).

| Role              | Live Radar Map & Telemetry |          Authorize / Manage Missions          |   View Audit Log   |
| ----------------- | :------------------------: | :-------------------------------------------: | :----------------: |
| **`OPERATOR`**    |        ✅ Read-only        |              ❌ `403 Forbidden`               | ❌ `403 Forbidden` |
| **`COMMANDER`**   |          ✅ Full           |     ✅ Authorize, Start, Complete, Abort      | ✅ Paginated read  |
| **`SUPER_ADMIN`** |          ✅ Full           | ❌ Operational orders reserved to `COMMANDER` | ✅ Paginated read  |

---

## Quickstart (Full Stack with Docker Compose)

### Prerequisites

- **Docker** & **Docker Compose** (Docker Desktop on Windows/macOS or Docker Engine on Linux)

### 1. Clone and Launch All 9 Containers

```bash
git clone https://github.com/PierangeloCap/Aegis-Sea.git
cd Aegis-Sea
docker compose up -d --build
```

_(First build takes ~2–4 minutes while Maven and npm dependencies are cached in multi-stage Docker layers.)_

### 2. Verify All 9 Containers Are Healthy

```bash
docker compose ps
```

All 9 services (`aegis-auth-db`, `aegis-vessel-db`, `aegis-ops-db`, `aegis-auth-service`, `aegis-vessel-service`, `aegis-mission-service`, `aegis-audit-service`, `aegis-api-gateway`, `aegis-frontend`) will reach `Up (healthy)` via orchestrated `depends_on: condition: service_healthy` checks.

### 3. Open the Tactical Command Center

Navigate to **`http://localhost`** in your browser:

- Register a new user choosing **`COMMANDER`** to unlock interception orders and audit logs (or **`OPERATOR`** to test RBAC restrictions).
- Top-left badge shows **`STOMP LIVE`** (real-time WebSocket stream) and top-right badge shows **`GW UP`** (`/actuator/health`).

### 4. Stop the Stack

```bash
docker compose down      # Stops & removes containers, preserves DB volumes
docker compose down -v   # Full reset (also wipes PostgreSQL/PostGIS volumes)
```

---

## Key API Endpoints (via Gateway `:8080` or Nginx `:80`)

| Domain            | Method & Path                                                   | Access                      | Description                                                                       |
| ----------------- | --------------------------------------------------------------- | --------------------------- | --------------------------------------------------------------------------------- |
| **Auth**          | `POST /api/auth/register`, `POST /api/auth/login`               | Public                      | Register account & obtain JWT                                                     |
| **Radar**         | `GET /api/vessels`, `GET /api/zones`                            | Authenticated               | Current AIS fleet & PostGIS restricted polygons                                   |
| **Resolution**    | `POST /api/vessels/{id}/resolve`                                | Authenticated               | Restarts distressed engines / escorts intruder out of restricted zone to `NORMAL` |
| **Demo Director** | `POST /api/demo/traffic`, `/intrusion`, `/distress`             | Authenticated               | Live interview simulation triggers                                                |
| **Streaming**     | `WS /ws` (`/topic/vessels`, `/topic/alerts`)                    | STOMP                       | Real-time 1 Hz position & geofencing alert stream                                 |
| **Missions**      | `GET /api/missions`, `GET /api/assets`                          | Authenticated               | List missions and tactical fleet availability                                     |
| **Interception**  | `POST /api/missions/intercept`, `PUT /api/missions/{id}/status` | `COMMANDER`                 | Atomic asset dispatch & mission lifecycle transitions                             |
| **Audit**         | `POST /api/audit`, `GET /api/audit`                             | `COMMANDER` / `SUPER_ADMIN` | Append-only UTC log (`PUT`/`DELETE` → `405`)                                      |

---

## CI/CD Pipeline (GitHub Actions)

Defined in [`.github/workflows/ci.yml`](.github/workflows/ci.yml), triggered on every push/PR to `main`:

1. **`backend-tests` (5 parallel jobs):** Runs `./mvnw test -B` on JDK 21 across all 5 Java services (85 tests).
2. **`frontend-build` (1 job):** Runs `npm ci && npm run build` for Angular 22 on Node 24 LTS with strict bundle budgets.
3. **`docker-build` (6 parallel jobs, gated on tests + build):** Builds all 6 multi-stage Docker images with per-service Buildx GHA cache (and automatically pushes `:latest` + `:<sha>` to Docker Hub when `DOCKERHUB_USERNAME` and `DOCKERHUB_TOKEN` secrets are configured).

---

## 2-Minute Live Demo Script (Portfolio & Technical Interviews)

1. **`0:00 – 0:20` | Full-Stack Architecture & Boot**
   - Show `docker compose ps` with all **9 containers `healthy`** (private backend network, single Nginx + Gateway entrypoint).
   - Open `http://localhost`, log in as **`COMMANDER`**, and point out **`STOMP LIVE`**, **`GW UP`**, the 15 live AIS vessels (12 civil green, 3 military patrol cyan), and the 3 PostGIS restricted polygons.
2. **`0:20 – 0:55` | Scenario 1 & 2 — Traffic + PostGIS Geofencing Intrusion & Interception**
   - Click **`+ Aggiungi Traffico`** to inject 3 merchant vessels.
   - Click **`! Simula Intrusione`**: a hostile `Ghost Raider` spawns inside the Red Defense Zone (_Stretto di Sicilia_), triggering a real PostGIS `ST_Contains` alert.
   - Click the red vessel → **`Autorizza Intercettazione`** (auto-selects fastest available asset, e.g. `UAV-PRED-01` at Sigonella) → open **Missioni & Asset** → click **`Avvia`**.
   - Watch the map auto-focus as `UAV-PRED-01` flies along the purple vector from Sigonella to **`ON TARGET`**.
   - Click **`Completa`**: the intruder is escorted out of the Red Zone and turns **green (`NORMAL`)**, while `UAV-PRED-01` returns **`AVAILABLE`**.
3. **`0:55 – 1:25` | Scenario 3 — Vessel Distress (SAR)**
   - Click **`▲ Simula Avaria`**: a civil vessel drops to `0.0 kn` (`SUSPICIOUS`, yellow) and raises a distress alert.
   - Authorize & launch SAR mission → click **`Completa`**: engines restart (`12.5 kn`) and the ship resumes navigation in **green (`NORMAL`)**.
4. **`1:25 – 1:50` | Immutability & RBAC Security**
   - Open **Audit Log** to show paginated UTC append-only records (explain compile-time + JPA + HTTP `405` immutability).
   - Log in as **`OPERATOR`** to demonstrate that interception actions and audit tabs are blocked both in the UI and server-side (`403 Forbidden` at Gateway & service layers).
5. **`1:50 – 2:00` | CI/CD Verification**
   - Show the **GitHub Actions** tab with **12/12 green jobs** (85 automated backend tests, Angular 22 build, and 6 multi-stage Docker images).
