# WattVue Backend — Spring Boot 3

Solar ROI Analytics Platform backend. Matches every API endpoint in `src/services/api.js`.

---

## Tech Stack

| Layer       | Technology                          |
|-------------|-------------------------------------|
| Framework   | Spring Boot 3.2.5 (Java 17)         |
| Database    | PostgreSQL (via JPA / Hibernate)    |
| Auth        | JWT (jjwt 0.11.5) + Spring Security |
| Excel Parse | Apache POI 5.2.5                    |
| PDF         | iText PDF 5.5.13                    |
| Email       | Spring Mail (SMTP)                  |
| Build       | Maven                               |

---

## Project Structure

```
src/main/java/com/wattvue/
├── WattVueApplication.java         # Entry point
├── config/
│   └── SecurityConfig.java         # CORS + JWT security chain
├── controller/
│   ├── AuthController.java          # POST /api/auth/login|register|logout
│   ├── CustomerController.java      # CRUD /api/customers
│   ├── UploadController.java        # POST /api/uploads/excel
│   ├── AnalyticsController.java     # GET  /api/analytics/*
│   └── ReportController.java        # /api/reports/*
├── dto/                             # Request/Response DTOs
├── exception/                       # GlobalExceptionHandler
├── model/                           # JPA Entities
│   ├── User.java
│   ├── Customer.java
│   ├── Upload.java
│   ├── SolarData.java
│   └── Report.java
├── repository/                      # Spring Data JPA repos
├── security/
│   ├── JwtUtil.java                 # Token generation & validation
│   ├── JwtAuthFilter.java           # Filter applied before every request
│   └── WattVueUserDetailsService.java
└── service/
    ├── AuthService.java
    ├── CustomerService.java
    ├── UploadService.java           # Excel parsing (4 strategies)
    ├── AnalyticsService.java        # ROI / Variance / KPI calculations
    └── ReportService.java           # PDF generation + email
```

---

## API Endpoints

### Auth
| Method | Endpoint              | Auth | Description         |
|--------|-----------------------|------|---------------------|
| POST   | /api/auth/login       | ✗    | Login → JWT token   |
| POST   | /api/auth/register    | ✗    | Register new user   |
| POST   | /api/auth/logout      | ✓    | Stateless (client drops token) |

### Customers
| Method | Endpoint                       | Description            |
|--------|--------------------------------|------------------------|
| GET    | /api/customers                 | List all               |
| GET    | /api/customers/{id}            | Get by ID              |
| GET    | /api/customers/search?q=...    | Search by name/email/city |
| POST   | /api/customers                 | Create                 |
| PUT    | /api/customers/{id}            | Update                 |
| DELETE | /api/customers/{id}            | Delete                 |

### Uploads
| Method | Endpoint                       | Description              |
|--------|--------------------------------|--------------------------|
| POST   | /api/uploads/excel             | Upload .xlsx/.xlsm file  |
| GET    | /api/uploads?customerId={id}   | Upload history           |

### Analytics
| Method | Endpoint                            | Description                    |
|--------|-------------------------------------|--------------------------------|
| GET    | /api/analytics/dashboard-kpis       | Total customers, uploads, ROI  |
| GET    | /api/analytics/roi/{customerId}      | Full ROI breakdown             |
| GET    | /api/analytics/variance/{customerId} | Daily variance chart data      |
| GET    | /api/analytics/loss/{customerId}?start=7-Nov&end=15-Nov | System loss calc |

### Reports
| Method | Endpoint                            | Description              |
|--------|-------------------------------------|--------------------------|
| POST   | /api/reports/generate/{customerId}  | Generate PDF report      |
| GET    | /api/reports/history/{customerId}   | Report history           |
| POST   | /api/reports/email/{reportId}        | Email report to customer |
| GET    | /api/reports/download/{reportId}     | Download PDF             |

---

## Setup

### 1. Prerequisites
- Java 17+
- PostgreSQL 14+
- Maven 3.9+

### 2. Database
```sql
CREATE DATABASE wattvue;
```

### 3. Environment Variables
Copy `.env.example` and set:
```
DATABASE_URL=jdbc:postgresql://localhost:5432/wattvue
DB_USERNAME=postgres
DB_PASSWORD=yourpassword
JWT_SECRET=your-min-256-bit-secret-here
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=your@gmail.com
MAIL_PASSWORD=your-app-password
CORS_ORIGINS=http://localhost:5173,http://localhost:5175
```

### 4. Run
```bash
mvn spring-boot:run
```
Server starts on `http://localhost:8080`.

### 5. First User
Register via:
```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Admin","email":"admin@wattvue.com","password":"password123"}'
```

---

## Excel File Format

The upload service auto-detects your WattVue `.xlsm` format:

| Priority | Sheet Name     | Columns                                          |
|----------|----------------|--------------------------------------------------|
| 1st      | Daily Summary  | Row Labels \| Sum of Actual_kWh \| Sum of Variance_kWh |
| 2nd      | Merged         | Timestamp \| Actual_kWh \| PVWatts_kWh           |
| 3rd      | Actual_Raw + PVWatts_Raw | Auto-aggregated by day              |
| 4th      | Any sheet      | Month \| Estimated kWh \| Actual kWh             |

---

## Deploy to Railway

1. Create a PostgreSQL service on Railway
2. Link this repo
3. Set env vars in Railway dashboard
4. Railway auto-runs `mvn package && java -jar target/*.jar`
