# Bhawsar Shadi production foundation

This directory is the production backend foundation for the Android app. The existing APK remains a demo until the app is connected to this API and the AWS environment is deployed.

## Decisions
- Android client: Kotlin / Jetpack Compose (existing project is currently packaged as a ZIP in the repository; app integration follows after source extraction and review).
- Authentication: Amazon Cognito User Pool with passwordless SMS OTP. The Android app uses a public app client (no client secret); the API validates Cognito JWTs.
- API: NestJS / TypeScript, stateless containers.
- Data: Amazon RDS for PostgreSQL; Prisma migrations.
- Cache/rate limiting: Amazon ElastiCache for Redis.
- Photos: private S3 bucket; API issues short-lived presigned upload/download URLs.
- Notifications: Firebase Cloud Messaging.
- Hosting: AWS Mumbai (ap-south-1), Application Load Balancer + ECS Fargate, private RDS/Redis subnets, Secrets Manager, CloudWatch.
- No admin dashboard in this release. Operational access remains restricted to AWS/IAM; user reporting/blocking and account deletion are still required app features.

## API plan
1. `GET /api/v1/health` — liveness check; no secrets or dependency details.
2. `GET/PATCH /api/v1/me/profile` — authenticated profile.
3. `GET /api/v1/profiles` — paginated, filtered discovery; never return phone numbers.
4. `POST /api/v1/interests`, `GET /api/v1/interests`, `PATCH /api/v1/interests/:id`.
5. `POST /api/v1/photos/upload-url` — authenticated, constrained S3 upload URL.
6. `POST /api/v1/devices` — register FCM token.
7. `POST /api/v1/reports` and `POST /api/v1/blocks` — safety controls.
8. Account export/deletion endpoints before public launch.

## Delivery phases
- P0: backend skeleton, config validation, health endpoint, CI, Prisma schema.
- P1: Cognito SMS OTP setup, JWT verification, profile APIs and migrations.
- P2: preferences, discovery/search, interests, shortlist, S3 photo flow, FCM.
- P3: Android Retrofit/OkHttp integration, secure token storage, offline/error states.
- P4: security review, restore drill, load tests, staged rollout.

## Capacity and acceptance
2,000 registered/logged-in accounts is the product target, not a concurrency test result. Test 2,000 authenticated sessions plus a separately agreed active-request profile. Initial test profile: 300–500 active users with realistic think-time; then ramp to peak traffic. Acceptance targets: common read APIs p95 <500 ms under the agreed test, no unbounded queries, no lost interest writes, and graceful scaling. Record actual test results before claiming capacity.

## Local run
1. Copy `.env.example` to `.env` and set values.
2. Run `docker compose up --build`.
3. API health: `http://localhost:3000/api/v1/health`.

Never commit real AWS keys, Cognito secrets, SMS credentials, production URLs, or user data.
