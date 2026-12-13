# ADWebTechSolutions backend

Java 21 and Maven 3.9. Create PostgreSQL database `adwebtechsolutions`, set JDBC_DATABASE_URL, DB_USER, DB_PASSWORD, FRONTEND_ORIGIN, then `mvn spring-boot:run`. Run `mvn verify` for H2 integration tests. Railway keeps its existing database and environment variables.

API: GET /api/health; POST /api/enquiries with name, email, businessName, message (max 2000 characters). Successful requests return 201 and an ID. Invalid input returns 400 with a safe message and field-level validation errors where applicable. There is no public enquiry listing. Phase 2 separates persistence into a transactional service and adds API regression tests and CI. No schema migration is needed.

Before public launch add authenticated owner management, rate limiting/spam protection, a retention/deletion policy and monitoring. Never log enquiry payloads or commit database credentials.

## Owner login
Admin is disabled unless all four Railway backend variables are set: ADMIN_USERNAME, ADMIN_EMAIL, ADMIN_PASSWORD (12+ characters, max 72 UTF-8 bytes), ADMIN_JWT_SECRET (base64 encoding of at least 32 random bytes). Generate a unique secret locally, e.g. `openssl rand -base64 32`. Keep password and signing secret private and never put them in the frontend. Password is BCrypt-hashed in memory at startup; the original is supplied through a secret environment variable. A single configured owner can log in with email or username; no public signup. JWTs are valid for 30 minutes, sign-out clears the frontend token, and rotating the signing key revokes all existing tokens. Admin GET /api/admin/enquiries is paginated and requires the admin scope. Login has a coarse per-instance limit of 10 attempts per minute; use distributed rate limiting/MFA and server-side token revocation before scaling or wider launch. Existing database schema unchanged. Test credentials in AdminSecurityTest are fixtures only.

## Phase 4.1 owner CRM
Admin-only overview, paginated search by name/email/business, status filters and lead updates with private notes and optional follow-up date. Existing enquiries default to NEW. Additive schema.sql runs on startup; back up the database before merging. No new environment variables. Dates are recorded for reference; reminders are not sent automatically.

## Phase 4.3: Website content management
GET /api/content returns the published content snapshot (version 0 and null content until first publication). Admin GET/POST /api/admin/content require the existing admin JWT. Publish requires the current version, validates allowed public fields, safe URL schemes, unique slugs and bounded image/payload sizes. Updates are atomic and reject conflicting versions. The additive site_content table stores only public website content; no private CRM data is included. Back up PostgreSQL before release. No new environment variables; uploaded compressed screenshots are stored in the snapshot, not cloud object storage. No server-side draft persistence or version history yet.
