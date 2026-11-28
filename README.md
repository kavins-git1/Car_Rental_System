# CarRental

CarRental is a single-company rental application with a React and TypeScript client, a Spring Boot REST API, and a MySQL database. The customer can search for cars, reserve a date range, pay with Razorpay Test Mode, and manage bookings. Company admins manage fleet listings and rentals. A trusted backend operator grants and revokes admin access.

## Layout and architecture

| Screen | Main workflow |
| --- | --- |
| Home | Select a pickup location and dates, or browse featured cars |
| Cars | Search by make, model, or features, apply filters, sort, and paginate |
| Car details | Browse photos, check a date range, and reserve a car |
| Account | Register as a customer or sign in |
| My Bookings | See rental and payment status, continue to checkout, or cancel eligible bookings |
| Payment | Open Test Mode checkout, see verification results, and retry when eligible |
| Admin | View metrics and revenue, add and edit cars, manage bookings, customers, and payments |

The screenshot references establish the pale blue home and catalog sections, centered search forms, vehicle photography, booking summary cards, and admin sidebar and tables. The layout collapses the public navigation on phones and gives admin tables horizontal scrolling.

The frontend uses Vite, React Router, Redux Toolkit, Tailwind CSS, Axios, Lucide, React Hook Form, and Zod. The backend uses controllers for HTTP, DTOs for the public contract, services for business rules, and Spring Data and Hibernate for persistence. Flyway applies versioned database migrations at startup. The car row is the serialization point for changes to a car’s availability. Payment data and booking data have separate state.

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKENS : holds
    USERS ||--o{ BOOKINGS : makes
    CARS ||--o{ CAR_IMAGES : displays
    CARS ||--o{ BOOKINGS : reserves
    BOOKINGS ||--|| PAYMENTS : tracks
    BOOKINGS ||--o{ BOOKING_STATUS_HISTORY : records
    USERS o|--o{ BOOKING_STATUS_HISTORY : changes
    USERS {
        bigint id PK
        varchar email UK
        varchar role
        varchar status
    }
    CARS {
        bigint id PK
        decimal daily_price
        varchar status
    }
    BOOKINGS {
        bigint id PK
        bigint customer_id FK
        bigint car_id FK
        date pickup_date
        date return_date
        decimal daily_price
        decimal total
        timestamp expires_at
        varchar status
    }
    PAYMENTS {
        bigint id PK
        bigint booking_id FK,UK
        varchar gateway_order_id UK
        varchar gateway_payment_id UK
        varchar status
        varchar refund_status
    }
```

Supporting tables persist webhook event IDs, admin audit entries, image deletion jobs, and the one-time provisioning markers.

## Run locally

You need Java 21, Maven 3.9, Node 22.12 or newer, and MySQL 8.0.16 or newer. Docker Compose can start MySQL if you do not already have an instance.

1. Copy the root `.env.example` to `.env`, set separate local MySQL passwords, then run `docker compose up -d mysql` from the root. If port 3306 is in use, set `MYSQL_PORT` and update the backend connection URL. With an existing MySQL instance, create an empty `car_rental` database and a dedicated application user. Use `utf8mb4` and UTC. Flyway creates the tables.
2. In `car-rental-backend`, copy `.env.example` to `.env`. Set `DB_PASSWORD` to the app database password and `JWT_SECRET` to a randomly generated secret of at least 32 bytes. One way to generate it is `node -e "console.log(require('node:crypto').randomBytes(48).toString('base64'))"`. Store the value in the backend environment.
3. To bootstrap the first admin, set `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD`. Use a strong password of at least 12 characters. Start the app before exposing public registration. The bootstrap slot is consumed in the database after the account is created. Remove the bootstrap password from the environment after verifying sign-in.
4. From `car-rental-backend`, run `mvn spring-boot:run`. Check `http://localhost:8080/actuator/health`.
5. In a second terminal, open `car-rental-frontend` and run `npm ci` followed by `npm run dev -- --strictPort`. Open `http://localhost:5173`. Vite forwards local `/api` calls to port 8080. Copy the frontend environment example only if you need to override the default API path.
6. Add Cloudinary credentials before uploading car images. Sign in as the bootstrap admin, open **Add Car**, enter the car details, upload a JPEG or PNG, then choose **Save and list car**. A fresh database starts with an empty fleet. The home hero is an original generated illustration and is independent of inventory.

### Grant or revoke admin access

1. Ask the staff member to register a dedicated account using their own password. Confirm their identity and verify they can sign in to that exact account. Public registration does not verify email ownership.
2. From `car-rental-backend`, build the backend with `mvn package`. Run the command below using the configuration and database credentials for the intended environment.

```powershell
java -jar target/car-rental-backend-1.0.0.jar "--admin-grant=staff@example.com"
```

3. Have the staff member sign in again through the regular sign-in page. To remove access, run the same command with `--admin-revoke=staff@example.com`. The account returns to the customer role.

The command runs without starting an HTTP server. It updates the role in the `users` table, revokes existing sessions, and records the change in the audit log. Keep shell and database access restricted to trusted operators. Historical email approval records remain in the database.

## Booking and payment rules

- Rental dates use the company timezone, which defaults to Asia/Kolkata. A rental includes the pickup day and excludes the return day. For example, 10–12 December is two rental days and permits another rental to start on 12 December. This version uses the same company location for pickup and return.
- A successful reservation creates a pending hold for 20 minutes by default. Active pending holds and confirmed bookings block overlapping intervals. The booking captures the daily price, total, currency, and location as snapshots. Prices and gateway orders come from the server.
- A verified captured payment automatically confirms an active hold. The hold expires if capture is first verified after the deadline. For a captured payment associated with an expired, rejected, or cancelled booking, the backend queues an automatic full refund while preserving any replacement reservation.
- Customers and admins can cancel pending bookings. A confirmed booking can be cancelled before the pickup date. Admins can reject pending bookings and mark confirmed bookings complete from the return date onward. The dashboard reports the value of captured payments retained for the month, excluding refunds and payments queued for refund.
- Razorpay Test Mode checkout reuses an existing order for eligible retries. Checkout callbacks require an HMAC signature and an authoritative payment lookup. Signed webhooks and the scheduled reconciliation job process captures even if the customer closes checkout. The reconciliation job checks unresolved orders created in the last 30 days; signed webhooks can still process later events.
- Paid cancellations queue a full refund through a persistent payment record. A stable Razorpay idempotency key is reused on transport retries. `REFUNDED` means Razorpay reported the full refund as processed. If the gateway reports a terminal failure, review the payment in the admin panel and resolve it in the Razorpay dashboard. Gateway refunds issued independently of a cancelled booking require accounting review.
- Archived cars remain in history. A live listing needs a photo. Fleet status changes that would remove a car from search are blocked while it has upcoming reservations.

### Test Razorpay

1. In the Razorpay dashboard, select **Test Mode** and set automatic capture for the integration. Generate credentials and set `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET` in the backend. The application rejects a live key ID.
2. Create a Test Mode webhook for `https://<backend>/api/payments/webhook` and set the same secret in `RAZORPAY_WEBHOOK_SECRET`. Enable `payment.captured`, `payment.failed`, `order.paid`, `refund.created`, `refund.processed`, and `refund.failed`. Use a staging endpoint or a trusted HTTPS tunnel for localhost testing.
3. Sign in as a customer, choose an available car and future dates, and pay using Razorpay’s documented test payment details. Check confirmation in **My Bookings** and verify the gateway transaction reference in **Manage Payments**.
4. Repeat with a failed or dismissed checkout, then retry before the hold expires. Cancel a confirmed booking before its pickup date and observe the refund state change when Razorpay processes it.

[Razorpay Checkout and test payment instructions](https://razorpay.com/docs/payments/payment-gateway/web-integration/standard/integration-steps) · [Webhook validation](https://razorpay.com/docs/webhooks/validate-test) · [Cloudinary upload API](https://cloudinary.com/documentation/image_upload_api_reference)

## REST API

The base path is `/api`. JSON requests use `Content-Type: application/json`. Roles use `Authorization: Bearer <accessToken>`. For login, registration, refresh, and logout in Postman, send `X-Requested-With: CarRental` and enable Postman’s cookie jar. A browser uses the HttpOnly cookie for refresh and stores its access token in memory. Access tokens last ten minutes and refresh families last up to seven days. List endpoints return `{ items, total, page, size }` unless noted otherwise. Pagination starts at zero.

| Method and endpoint | Access | Payload or filters |
| --- | --- | --- |
| POST `/auth/register` | Public | `name`, `email`, `password` |
| POST `/auth/login` | Public | `email`, `password` |
| POST `/auth/refresh`, `/auth/logout` | Refresh cookie | No JSON body |
| GET `/users/me` | Signed in | Current account |
| GET `/cars` | Public | `q`, `category`, `transmission`, `fuelType`, minimum `seats`, `minPrice`, `maxPrice`, `location`, `pickupDate`, `returnDate`, `sort`, `page`, `size` |
| GET `/cars/locations` | Public | Active pickup locations as an array |
| GET `/cars/{id}` | Public | Active car details |
| GET `/cars/{id}/availability` | Public | `pickupDate`, `returnDate` in ISO calendar format |
| GET `/admin/cars`, `/admin/cars/{id}` | Admin | Catalog filters and optional car `status` |
| POST `/admin/cars`, PUT `/admin/cars/{id}` | Admin | Car specifications listed below |
| PATCH `/admin/cars/{id}/status`, DELETE `/admin/cars/{id}` | Admin | `status` for PATCH. DELETE archives the listing |
| POST `/admin/cars/{id}/images` | Admin | Multipart `files`, optional zero-based `primary` |
| PATCH `/admin/cars/{id}/images/{imageId}/primary`, DELETE `/admin/cars/{id}/images/{imageId}` | Admin | No JSON body |
| POST `/bookings` | Customer | `carId`, `pickupDate`, `returnDate` |
| GET `/bookings/my`, `/bookings/{id}` | Booking owner | Pagination on history |
| PATCH `/bookings/{id}/cancel` | Booking owner | No JSON body |
| GET `/admin/bookings`, `/admin/bookings/{id}` | Admin | `q`, `status`, `from`, `to`, `page`, `size` on list |
| PATCH `/admin/bookings/{id}/status` | Admin | `status` |
| POST `/payments/create-order` | Booking owner | `bookingId` |
| POST `/payments/verify` | Booking owner | `bookingId`, `orderId`, `paymentId`, `signature` |
| POST `/payments/webhook` | Signed Razorpay event | Raw JSON plus `X-Razorpay-Signature` and `X-Razorpay-Event-Id` |
| GET `/payments/{id}` | Booking owner | Payment database ID |
| GET `/admin/payments` | Admin | `status`, `page`, `size` |
| GET `/admin/dashboard` | Admin | Fleet, booking, and revenue KPIs |
| GET `/admin/customers`, `/admin/customers/{id}/bookings` | Admin | Search by `q` on list and pagination |
| PATCH `/admin/customers/{id}/status` | Admin | `ACTIVE` or `BLOCKED` |

Car writes accept `brand`, `model`, `manufactureYear`, `dailyPrice`, `category`, `transmission`, `fuelType`, `seats`, `location`, and `description`. Cars start as `INACTIVE`. Supported catalog sorts are `recent`, `price-asc`, `price-desc`, and `year`. Typical errors are 400 for invalid input, 401 for expired authentication, 403 for wrong role, 404 for inaccessible records, 409 for conflicting changes, and 503 for unavailable integrations.

## Tests

From the backend directory, run `mvn test`. Integration tests apply Flyway to an isolated H2 database in MySQL compatibility mode and replace network clients with Mockito. For MySQL coverage, create a fresh dedicated test database and set `TEST_DB_URL`, `TEST_DB_USER`, and `TEST_DB_PASSWORD` before running the same command. The suite writes test users, cars, bookings, and payments. Point it only at a disposable database.

From the frontend directory, run `npm ci`, `npm run lint`, `npm test`, and `npm run build`. Component tests cover account forms, the catalog and filters, booking, route protection, the dashboard, and payment states.

## Deploy

1. Provision an empty managed MySQL database. Set `DB_URL` to the provider’s full JDBC URL with TLS certificate and hostname verification. Put database credentials in the backend host’s secret store. The migrator needs DDL and DML permissions on this schema. You can set `SPRING_FLYWAY_USER` and `SPRING_FLYWAY_PASSWORD` to separate the migration account from the runtime account, which needs only SELECT, INSERT, UPDATE, and DELETE on the app schema. Schedule provider backups and test restoring to a separate database.
2. On Render or Railway, create a Docker-backed service rooted at `car-rental-backend`. The included Dockerfile runs the API as a non-root user. Set `SPRING_PROFILES_ACTIVE=prod`, the host-provided `PORT`, `JWT_SECRET`, `FRONTEND_ORIGIN`, and the database and integration settings from the env example. Register `/actuator/health` as the readiness path. Provision the first admin once, then remove the bootstrap password and redeploy.
3. In Vercel, set the project root to `car-rental-frontend`, the framework to Vite, and the output to `dist`. Set `VITE_API_URL` to the public HTTPS API URL including `/api`. The included Vercel config rewrites client-side routes to the app shell.
4. Prefer same-site custom domains such as `rental.example.com` and `api.example.com`, with `COOKIE_SAME_SITE=Lax`. When using different sites, `SameSite=None` with HTTPS is required for cross-site refresh cookies and some browsers still block them. Alternatively route `/api` through a trusted same-origin proxy, before the SPA rewrite, and use `VITE_API_URL=/api`. Set the backend’s frontend origin to the exact HTTPS origin with no trailing slash. Provision independent secrets and Razorpay webhooks per environment.
5. Confirm admin provisioning and sign-in, database migration, one real Cloudinary upload, and a Razorpay Test Mode payment and refund on staging before publishing the app.

## Operational boundaries

The repository includes source and deployment configuration. Cloudinary and Razorpay require accounts and environment-specific credentials. Starting with no Cloudinary credentials leaves draft car records editable but prevents uploading photos and publishing those listings. The authentication rate limiter is process-local. Apply a shared ingress rate limit if you deploy multiple replicas. If you change the company's timezone, set both `RENTAL_TIME_ZONE` on the API and `VITE_RENTAL_TIME_ZONE` on the frontend. A gateway-reported terminal refund failure needs operator review in Razorpay.

The home hero was generated using the built-in image tool. The brief requested a studio photograph of a complete silver executive sedan in left-facing side profile, with subtle wheel shadow, clean metallic reflections, a transparent background, and no logos or text.
