-- APK Compiler initial PostgreSQL schema.
-- Apply before 2026-12-03-source-archive-admin.sql.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE IF NOT EXISTS public.app_users (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email text NOT NULL UNIQUE,
  name text NOT NULL,
  password_hash text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.auth_sessions (
  id uuid PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES public.app_users(id) ON DELETE CASCADE,
  refresh_token_hash text NOT NULL UNIQUE,
  expires_at timestamptz NOT NULL,
  revoked_at timestamptz,
  last_used_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS auth_sessions_user_idx
  ON public.auth_sessions (user_id);
CREATE INDEX IF NOT EXISTS auth_sessions_expiry_idx
  ON public.auth_sessions (expires_at);

CREATE TABLE IF NOT EXISTS public.build_jobs (
  id varchar(32) PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES public.app_users(id) ON DELETE CASCADE,
  state text NOT NULL DEFAULT 'queued'
    CHECK (state IN ('queued','building','complete','failed','cancelled')),
  output_kind text NOT NULL DEFAULT 'apk',
  upload_key text,
  error text,
  artifacts jsonb NOT NULL DEFAULT '{}'::jsonb,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz
);

CREATE INDEX IF NOT EXISTS build_jobs_user_created_idx
  ON public.build_jobs (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS build_jobs_state_idx
  ON public.build_jobs (state, updated_at);
