-- Prepare an existing legacy group_invites table before the phase-1
-- foundation migration is applied. Older branches used a text code column,
-- while the canonical foundation schema uses UUID id/token columns.

DO $$
DECLARE
  v_has_table boolean := to_regclass('public.group_invites') is not null;
BEGIN
  IF v_has_table THEN
    ALTER TABLE public.group_invites ADD COLUMN IF NOT EXISTS id uuid;
    ALTER TABLE public.group_invites ADD COLUMN IF NOT EXISTS token uuid;

    UPDATE public.group_invites
      SET id = gen_random_uuid()
      WHERE id is null;
    UPDATE public.group_invites
      SET token = gen_random_uuid()
      WHERE token is null;

    ALTER TABLE public.group_invites ALTER COLUMN id SET NOT NULL;
    ALTER TABLE public.group_invites ALTER COLUMN token SET NOT NULL;

    CREATE UNIQUE INDEX IF NOT EXISTS group_invites_id_legacy_compat_idx
      ON public.group_invites(id);
    CREATE UNIQUE INDEX IF NOT EXISTS group_invites_token_legacy_compat_idx
      ON public.group_invites(token);
  END IF;
END;
$$;

-- CREATE OR REPLACE cannot change a PostgreSQL function return type.
-- Remove the legacy invite RPC signature before installing the UUID-token RPC.
DROP FUNCTION IF EXISTS public.gaga_group_create_invite(uuid, integer, integer);
DROP FUNCTION IF EXISTS public.gaga_group_revoke_invite(text);
DROP FUNCTION IF EXISTS public.gaga_group_join_by_invite(text);

NOTIFY pgrst, 'reload schema';
