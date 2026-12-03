-- Local builds are compiled on user devices. The API stores authorization,
-- usage and metadata only; project ZIPs and APK/AAB bytes never enter server storage.

ALTER TABLE public.app_users
  ADD COLUMN IF NOT EXISTS status text NOT NULL DEFAULT 'active',
  ADD COLUMN IF NOT EXISTS daily_build_limit integer;

ALTER TABLE public.build_jobs
  ADD COLUMN IF NOT EXISTS build_source text NOT NULL DEFAULT 'server';

CREATE INDEX IF NOT EXISTS build_jobs_local_usage_idx
  ON public.build_jobs(user_id, created_at DESC)
  WHERE build_source = 'local';

-- NULL daily_build_limit means no per-day cap until an administrator sets one.
-- Admins can set app_users.status to active/suspended/banned and daily_build_limit
-- to the account's daily allowance.
