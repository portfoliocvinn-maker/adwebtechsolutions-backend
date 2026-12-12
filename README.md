# ADWebTechSolutions backend

Java 21 and Maven 3.9. Create PostgreSQL database `adwebtechsolutions`, set JDBC_DATABASE_URL, DB_USER, DB_PASSWORD, FRONTEND_ORIGIN, then `mvn spring-boot:run`. Run `mvn verify` for H2 integration tests. Railway keeps its existing database and environment variables.

API: GET /api/health; POST /api/enquiries with name, email, businessName, message (max 2000 characters). Successful requests return 201 and an ID. Invalid input returns 400 with a safe message and field-level validation errors where applicable. There is no public enquiry listing. Phase 2 separates persistence into a transactional service and adds API regression tests and CI. No schema migration is needed.

Before public launch add authenticated owner management, rate limiting/spam protection, a retention/deletion policy and monitoring. Never log enquiry payloads or commit database credentials.
