# Task Management REST API

[![CI](https://github.com/oddproblem/Task-Management-REST-API/actions/workflows/ci.yml/badge.svg)](https://github.com/oddproblem/Task-Management-REST-API/actions/workflows/ci.yml)

A Spring Boot 4.0.3 + PostgreSQL REST API for per-user task management: stateless JWT authentication, USER/ADMIN role-based access control with method security, JPA auditing, paginated and filtered task queries, and an integration test suite that GitHub Actions runs against PostgreSQL 16 on every push.

## About

This project serves as both a **real-world task management solution** and a **comprehensive educational reference** for building enterprise-grade REST APIs with Spring Boot.

### Real-World Use Case
The Task Management API powers team productivity workflows where users can:
- Create, organize, and track tasks across projects
- Securely authenticate and manage their task lists
- Filter and page through tasks by status, priority and due date
- Let an ADMIN view every user's tasks and promote other users
- See when each task was created and last modified, and by whom (`createdAt`, `updatedAt`, `createdBy`)

This architecture directly applies to applications like project management tools (Jira-lite), team collaboration platforms, and personal productivity apps that require secure user isolation and efficient task persistence.

### Educational Value
This codebase is designed for developers learning Spring Boot who want to understand:

1. **Authentication & Authorization**
   - JWT token generation and validation
   - Stateless security without session storage
   - Role-based access control: USER and ADMIN roles, URL rules plus `@PreAuthorize` method security
   - User context extraction from Spring Security

2. **Layered Architecture Best Practices**
   - Clear separation: Controllers → Services → Repositories
   - Data Transfer Objects (DTOs) for request/response decoupling
   - Entity mapping with Hibernate ORM
   - Exception handling at application boundaries

3. **REST API Design**
   - RESTful endpoint conventions
   - Proper HTTP methods and status codes
   - Request validation and error responses
   - API documentation with Swagger/OpenAPI

4. **Database Design & ORM**
   - Relational data modeling (User-Task relationship)
   - JPA annotations and Hibernate configuration
   - Query optimization with Spring Data JPA
   - Transaction management in service layer

5. **Security Implementation**
   - Password encryption with bcrypt
   - CORS configuration for frontend integration
   - Protected endpoints with role-based checks
   - Data isolation ensuring users only access their tasks

### Who This Is For
- **Intermediate Java developers** transitioning to Spring Boot
- **Students** learning full-stack web application development
- **Teams** building internal tools or MVPs requiring secure authentication
- **Backend engineers** needing reference implementations of common patterns

## Visuals

Every square on the timeline is a task: solid when finished, outlined when coming up, red when overdue. Pick a day to see only its tasks.

<p align="center">
  <img src="ss/tasks.png" alt="Task list with a timeline of finished and upcoming tasks" width="90%">
</p>
<p align="center">
  <img src="ss/sign-in.png" alt="Sign-in page" width="64%">
  <img src="ss/mobile.png" alt="Task list on a phone" width="24%">
</p>

Tasks can be added in one line: `Send invoice friday !high` sets the due date and the priority.

## Architecture

### System Overview

```
┌─────────────────────────────────────────────────────────────┐
│                    Frontend (HTML/CSS/JS)                   │
│            Browser-based UI for Authentication & Tasks      │
└────────────────────────┬────────────────────────────────────┘
                         │ HTTP/REST + Bearer JWT
                         │
┌────────────────────────┴────────────────────────────────────┐
│               Spring Boot REST API (Port 8080)              │
│                                                             │
│  ┌─────────────────────────────────────────────────────┐   │
│  │            Controllers (HTTP Routes)                │   │
│  │  - AuthController (/auth/register, /auth/login)    │   │
│  │  - TaskController (/tasks CRUD endpoints)          │   │
│  │  - UserController (/users endpoints)               │   │
│  └──────────────────────┬──────────────────────────────┘   │
│                         │                                   │
│  ┌──────────────────────┴──────────────────────────────┐   │
│  │          Services (Business Logic)                  │   │
│  │  - TaskService (task operations & validation)      │   │
│  │  - UserService (user operations & queries)         │   │
│  │  - AuthenticationManager (credential validation)   │   │
│  └──────────────────────┬──────────────────────────────┘   │
│                         │                                   │
│  ┌──────────────────────┴──────────────────────────────┐   │
│  │        Repositories (Data Access Layer)            │   │
│  │  - TaskRepository (JPA queries)                    │   │
│  │  - UserRepository (user lookups)                   │   │
│  └──────────────────────┬──────────────────────────────┘   │
│                         │                                   │
│  ┌──────────────────────┴──────────────────────────────┐   │
│  │     Security & Middleware                          │   │
│  │  - JwtUtil (token generation & validation)         │   │
│  │  - SecurityConfig (Spring Security setup)          │   │
│  │  - GlobalExceptionHandler (error responses)        │   │
│  └─────────────────────────────────────────────────────┘   │
└────────────────────────┬────────────────────────────────────┘
                         │ SQL Queries (JDBC)
                         │
        ┌────────────────┴──────────────────┐
        │                                   │
        v                                   v
   ┌─────────────┐                   ┌───────────────┐
   │ PostgreSQL  │                   │  JPA/Hibernate│
   │  Database   │◄──────ORM─────────┤   (Mapping)   │
   │             │                   │               │
   │ Tables:     │                   │ JPA Entities: │
   │  - users    │                   │  - User       │
   │  - tasks    │                   │  - Task       │
   └─────────────┘                   └───────────────┘
```

### Layered Architecture

| Layer | Responsibility | Key Components |
|-------|-----------------|-----------------|
| **Presentation** | HTTP request handling, input validation, response formatting | `@RestController`, `@RequestMapping` |
| **Business Logic** | Core application logic, authorization checks, data transformation | `@Service`, domain services |
| **Persistence** | Data access abstraction, query definition, ORM mapping | `@Repository`, JPA queries, Hibernate |
| **Security** | Authentication, JWT token management, authorization | Spring Security, `JwtUtil`, `SecurityConfig` |
| **Infrastructure** | Exception handling, cross-cutting concerns, configuration | `GlobalExceptionHandler`, `@Configuration` |

### Data Model

**User Entity:**
- `id` (Long, Primary Key)
- `username` (String)
- `email` (String, Unique)
- `password` (String, BCrypt Hashed)
- `role` (String: `USER` or `ADMIN`; sign-up always creates `USER`)
- `createdAt`, `updatedAt` (filled by JPA auditing)

**Task Entity:**
- `id` (Long, Primary Key)
- `title` (String, up to 200 characters)
- `description` (String, optional, up to 2000 characters)
- `completed` (Boolean)
- `priority` (`LOW`, `MEDIUM`, `HIGH`; default `MEDIUM`)
- `dueDate` (date, optional)
- `userId` (Foreign Key → User, indexed)
- `createdAt`, `updatedAt`, `createdBy` (filled by JPA auditing; `createdBy` is the creator's email)
- `completedAt` (when the task was last finished; empty while it is open)

### Request/Response Flow

```
Client Request
    ↓
Controller (Parse & Validate)
    ↓
Service Layer (Business Logic & Authorization)
    ↓
Repository Layer (Database Query)
    ↓
Database (Persist/Retrieve)
    ↓
Repository → Service → Controller → Client Response
```

## Tech Stack

| Component | Technology | Purpose |
|-----------|-----------|---------|
| **Language** | Java 17 | Modern JDK with performance improvements |
| **Framework** | Spring Boot 4.0.3 | Rapid application development & embedded server |
| **Web** | Spring Web MVC | REST controller and request handling |
| **Security** | Spring Security + JJWT | Authentication and authorization |
| **Persistence** | Spring Data JPA + Hibernate | ORM and database abstraction |
| **Database** | PostgreSQL | Relational data persistence |
| **Documentation** | SpringDoc OpenAPI (Swagger) | Interactive API docs |
| **Build Tool** | Maven | Dependency management and build automation |

## Setup & Installation

### Prerequisites

- Java 17 or higher
- PostgreSQL database server
- Maven 3.8+

### Step 1: Clone the Repository

```bash
git clone https://github.com/oddproblem/Task-Management-REST-API.git
cd Task-Management-REST-API
```

### Step 2: Database Configuration

Create a PostgreSQL database:

```sql
CREATE DATABASE taskdb;
```

Configuration comes from environment variables; nothing secret is stored in the repo. Copy `.env.example` and set at least:

| Variable | Required | Notes |
|---|---|---|
| `DB_PASSWORD` | yes | No default: the app will not start without it (`SPRING_DATASOURCE_PASSWORD` also works) |
| `JWT_SECRET` | yes | Base64, at least 32 bytes decoded: `openssl rand -base64 48`. Shorter or non-Base64 values are rejected at start-up |
| `SPRING_DATASOURCE_URL` / `SPRING_DATASOURCE_USERNAME` | no | Default `jdbc:postgresql://localhost:5432/taskdb` / `postgres` |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | no | Creates (or promotes) the first ADMIN at start-up; password at least 12 characters |
| `JWT_EXPIRATION_MS` | no | Default 86400000 (24 h) |

### Step 3: Build and Run Backend

```bash
./mvnw clean spring-boot:run
```

The API will be available at `http://localhost:8080`

**Interactive API Documentation:** `http://localhost:8080/swagger-ui.html`

### Step 4: Start Frontend

Open a new terminal in the `frontend` directory:

```bash
cd frontend
python -m http.server 3000
```

Access the UI at `http://localhost:3000`

## API Reference

All endpoints require JWT authentication (except `/auth/register` and `/auth/login`).

### Authentication

| Method | Endpoint | Description | Body |
|--------|----------|-------------|------|
| `POST` | `/auth/register` | Create a new user account | `{ username, email, password }` |
| `POST` | `/auth/login` | Authenticate and receive JWT | `{ email, password }` |

**Response (Login/Register):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "email": "user@example.com"
}
```

**Usage:** Include token in Authorization header:
```
Authorization: Bearer <your_token>
```

### Users

| Method | Endpoint | Description | Auth Required |
|--------|----------|-------------|---------------|
| `GET` | `/users/me` | The caller's own profile | Any user |
| `GET` | `/users/{id}` | Get user by ID | ADMIN, or the user themselves (others get 403) |
| `GET` | `/users` | List all users | ADMIN only |

### Admin (ADMIN role only, protected by URL rule and `@PreAuthorize`)

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/admin/users?page=&size=&sort=` | Paginated list of all users |
| `PATCH` | `/admin/users/{id}/role` | Set role, body `{ "role": "USER" \| "ADMIN" }`; takes effect on the user's next request |
| `GET` | `/admin/tasks` | Every user's tasks, same filters as `GET /tasks` plus `userId` |

Without a token, or with an invalid or expired one, protected endpoints return **401**. With a valid token but the wrong role they return **403**. A task owned by someone else returns **404**, so task ids are not revealed.

**Response:**
```json
{
  "id": 1,
  "username": "john_doe",
  "email": "john@example.com",
  "role": "USER"
}
```

### Tasks

| Method | Endpoint | Description | Body | Auth Required |
|--------|----------|-------------|------|---------------|
| `POST` | `/tasks` | Create a new task | `{ title, description?, priority?, dueDate? }` | Yes |
| `GET` | `/tasks` | The current user's tasks, paginated and filterable (see below) | — | Yes |
| `GET` | `/tasks/{id}` | Get task by ID | — | Yes |
| `PUT` | `/tasks/{id}` | Update task details | `{ title, description?, priority?, dueDate? }` | Yes |
| `PATCH` | `/tasks/{id}/toggle` | Toggle task completion status | — | Yes |
| `DELETE` | `/tasks/{id}` | Delete a task | — | Yes |

**Filtering, paging and sorting `GET /tasks`:** `completed=true|false`, `priority=LOW|MEDIUM|HIGH`, `dueFrom` / `dueTo` (ISO dates), `page` (from 0), `size` (default 20, capped at 100), `sort=dueDate,asc`. Example: `GET /tasks?priority=HIGH&completed=false&dueTo=2027-01-31&sort=dueDate,asc`.

**Create Task Request:**
```json
{
  "title": "Implement user authentication",
  "description": "Add JWT-based login system",
  "priority": "HIGH",
  "dueDate": "2027-01-15"
}
```

**Paginated response (`GET /tasks`):**
```json
{
  "content": [
    {
      "id": 42,
      "title": "Implement user authentication",
      "description": "Add JWT-based login system",
      "completed": false,
      "priority": "HIGH",
      "dueDate": "2027-01-15",
      "userId": 1,
      "createdAt": "2026-12-10T08:30:00Z",
      "updatedAt": "2026-12-10T08:30:00Z",
      "createdBy": "user@example.com",
      "completedAt": null
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

## Project Structure

```
Task-Management-REST-API/
│
├── src/main/java/com/argha/taskapi/
│   ├── controller/                 # HTTP request handlers
│   │   ├── AuthController.java
│   │   ├── TaskController.java
│   │   └── UserController.java
│   │
│   ├── service/                    # Business logic layer
│   │   ├── TaskService.java
│   │   └── UserService.java
│   │
│   ├── repository/                 # Data access layer
│   │   ├── TaskRepository.java
│   │   └── UserRepository.java
│   │
│   ├── model/                      # JPA entities
│   │   ├── Task.java
│   │   └── User.java
│   │
│   ├── dto/                        # Request/response models
│   │   ├── TaskRequest.java
│   │   ├── TaskResponse.java
│   │   ├── AuthRequest.java
│   │   ├── AuthResponse.java
│   │   ├── RegisterRequest.java
│   │   └── UserResponse.java
│   │
│   ├── security/                   # Authentication & authorization
│   │   ├── JwtUtil.java
│   │   ├── SecurityConfig.java
│   │   └── JwtAuthenticationFilter.java
│   │
│   ├── exception/                  # Error handling
│   │   ├── ResourceNotFoundException.java
│   │   ├── GlobalExceptionHandler.java
│   │   └── ErrorResponse.java
│   │
│   ├── config/                     # Application configuration
│   │   └── OpenApiConfig.java
│   │
│   └── TaskapiApplication.java     # Main entry point
│
├── src/main/resources/
│   └── application.properties       # Configuration (DB, JWT secret, etc.)
│
├── frontend/                        # HTML/CSS/JavaScript UI
│   ├── index.html
│   ├── style.css
│   ├── script.js
│   └── ss/                         # Screenshots
│
├── pom.xml                          # Maven dependencies
└── README.md                        # This file
```

## Key Design Patterns

### 1. Layered Architecture
Request flows through Controllers → Services → Repositories, with clear separation of concerns at each layer.

### 2. JWT-Based Stateless Authentication
- Tokens generated on login contain user identity
- Token validation performed on each protected endpoint
- No server-side session storage required

### 3. Entity Authorization
- Every task operation verifies ownership before allowing modification
- Services extract authenticated user from `SecurityContext`
- Prevents cross-user data access

### 4. Exception Handling
- `GlobalExceptionHandler` maps known errors to 4xx; anything unexpected is logged and returned as a generic 500
- Standardized error responses with HTTP status codes
- Validation errors include field-level details

## Security Considerations

- **Password Security:** Passwords are bcrypt-hashed with Spring Security
- **No default secrets:** `DB_PASSWORD` and `JWT_SECRET` have no fallback values, so a misconfigured deployment fails at start-up instead of running with a known key
- **Roles from the database:** the role inside the JWT is informational; each request loads authorities from the database, so a demotion or a deleted account takes effect immediately
- **Mass assignment:** registration ignores any `role` field; only an ADMIN can change roles
- **CORS:** Configure allowed origins based on your frontend deployment
- **HTTPS:** Always use HTTPS in production environments
- **Not implemented yet:** refresh tokens and rate limiting

## Testing

```bash
./mvnw verify      # tests + JaCoCo coverage report in target/site/jacoco/
```

Locally the suite runs on in-memory H2 (PostgreSQL mode). GitHub Actions (`.github/workflows/ci.yml`) starts a `postgres:16` service container and runs the same suite against real PostgreSQL, uploading the coverage report as an artifact.

| Test class | What it covers |
|---|---|
| `ApiSecurityAndPaginationTest` | Full HTTP flow through the security chain: 401 for missing, tampered and deleted-user tokens; 403 for USER on admin endpoints; self-only user reads; role promotion taking effect on the next request; no self-assigned ADMIN at sign-up; cross-user task access returning 404; audit fields; page/size/cap/sort; filters by status, priority and due date |
| `JwtUtilTest` | Round trip, wrong key, expiry, short and non-Base64 secrets rejected |
| `PostgresDialectTest` | Runs only in CI: asserts the database is PostgreSQL and the all-filters-null query works there |
| `TaskServiceTest`, `UserServiceTest` | Mockito unit tests for the service layer |

## Troubleshooting

### Database Connection Error
- Verify PostgreSQL is running: `psql -U postgres`
- Check database name in `application.properties`
- Ensure credentials are correct

### JWT Token Invalid
- Verify `JWT_SECRET` matches between token generation and validation
- Check token hasn't expired
- Ensure `Authorization` header format is correct: `Bearer <token>`

### CORS Errors
- Frontend may be blocked by CORS policy
- Configure allowed origins in `SecurityConfig`
- Ensure frontend and backend URLs are correctly set

## Development Workflow

1. **Adding a New Endpoint:**
   - Create method in corresponding `Controller`
   - Add business logic to `Service`
   - Define database query in `Repository`
   - Create DTO classes for request/response
   - Update Swagger documentation

2. **Adding Authentication:**
   - Annotate method with `@PreAuthorize` or check in service layer
   - Extract authenticated user via `SecurityContextHolder`
   - Verify user has access to requested resource

3. **Database Migration:**
   - Modify entity in `model/` directory
   - Update repository queries if needed
   - Hibernate updates the schema (`ddl-auto=update`); there are no versioned migrations yet

## License

This project is open-source and available for educational and commercial use.

## Author

**Argha Saha** ([@oddproblem](https://github.com/oddproblem))

Built to practise Spring Boot security, persistence and testing patterns end to end.
