# Connect SRUN to Supabase

## 1. Create the Supabase project

Create a project at [supabase.com](https://supabase.com), then open **Project Settings → API**. Copy the **Project URL** and the **anon/public key**. Do not put the `service_role` key in an Android app.

## 2. Create the tables and policies

In the Supabase dashboard, open **SQL Editor → New query**, paste the contents of [`supabase_schema.sql`](./supabase_schema.sql), and run it. The script creates the profile, daily step, and restore tables, the row-level security policies, and the restore RPC.

## 3. Add the app credentials locally

Open the project's root `local.properties` file (the same file that contains `sdk.dir`) and append:

```properties
SUPABASE_URL=https://YOUR_PROJECT_ID.supabase.co
SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_PUBLIC_KEY
```

Replace both values with those from **Project Settings → API**. Keep this file local; never commit it. The app reads these values at build time.

## 4. Configure email authentication

In Supabase, open **Authentication → Providers → Email** and enable email/password sign-in. If email confirmation is on, new users must confirm their email before signing in. For a quick development test, you may turn confirmation off; enable it again before production.

## 5. Build and run

Sync Gradle in Android Studio, then run the app on an Android phone with a step-counter sensor. Allow the physical-activity permission when prompted. Registration creates the Supabase Auth account; profile and daily step records are then saved to the database. The Restore action calls the database function, which enforces the monthly limit and eligibility on the server.

Without credentials, SRUN opens in offline preview mode; its preview data is stored only on that device. The initial prototype keeps step history locally as well as syncing current-day totals when signed in.

## Current MVP notes

- The baseline daily goal is 5,000 steps.
- Step readings use Android's `TYPE_STEP_COUNTER` sensor and the app's local date.
- The Android app uses only the Supabase anon/public key. Row-level security is required; the SQL creates policies that scope records to the signed-in user.
- Restore eligibility in SQL is limited to the preceding seven days. The Restore does not change the recorded step count.
