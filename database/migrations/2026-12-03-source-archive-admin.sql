-- APK Compiler source archive and administrator access.
ALTER TABLE public.app_users
  ADD COLUMN IF NOT EXISTS is_admin boolean NOT NULL DEFAULT false;

ALTER TABLE public.build_jobs
  ADD COLUMN IF NOT EXISTS source_filename text,
  ADD COLUMN IF NOT EXISTS user_hidden boolean NOT NULL DEFAULT false;

CREATE INDEX IF NOT EXISTS build_jobs_admin_archive_idx
  ON public.build_jobs (created_at DESC)
  WHERE upload_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS build_jobs_visible_user_idx
  ON public.build_jobs (user_id, created_at DESC)
  WHERE user_hidden = false;
