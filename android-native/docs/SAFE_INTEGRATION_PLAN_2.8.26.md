# GaGa Safe Integration Plan — Release Candidate 2.8.26

## Branch policy

- Integration branch: `integration/gaga-release-2.8.26-safe`
- Base: `main` at `ae668a683b0a8b50885a19014974fe78262feb62`
- GitHub identity: `omarouma` (OUMAGA)
- This branch is isolated. Do not merge to `main`, deploy Supabase migrations, publish an APK/AAB, or alter production services without explicit approval.
- Preserve the GaGa 2.8.24 visual design language. Do not remove existing user-facing functionality to make an incomplete feature appear finished.

## Current release blockers

### P0 — Group invitation migration incompatibility

The two reviewed feature branches define incompatible versions of `public.group_invites` and `public.gaga_group_create_invite(uuid, integer, integer)`.

- The older group-call migration uses a text `code` primary key and returns `jsonb` from `gaga_group_create_invite`.
- The newer group-foundation migration expects UUID `id` / `token` columns, references `group_invites(id)`, and changes the same RPC to return `uuid`.
- `CREATE TABLE IF NOT EXISTS` does not reconcile an already-existing legacy table.
- PostgreSQL cannot use `CREATE OR REPLACE FUNCTION` to change a function's return type.

**Required remediation:** inspect the target schema and migration history; define one canonical UUID-token model; provide a safe migration for existing legacy invitation rows; preserve old-client compatibility where required; recreate or version the RPC explicitly; reconcile foreign keys, indexes, grants and RLS; test both clean-install and upgrade-from-legacy paths on disposable databases. Production migration is prohibited until both paths pass.

### P0 — Multi-participant call signalling

The current Android `CallViewModel` filters inbound signals against a single `peerId`. A group call has multiple remote participants, so this peer-to-peer assumption cannot be reused unchanged.

**Required remediation:** introduce call-scoped, participant-aware signalling; validate sender membership and call state server-side; make accept/reject/leave semantics explicit per participant; make terminal call state idempotent; reconcile Supabase call records, LiveKit room events and push notifications. Test late joins, concurrent accept/reject, participant departure, caller departure, reconnect and stale invitations.

## Integration sequence

1. Reconcile database migrations and authorization rules.
2. Integrate group-call creation, participant-aware signalling and LiveKit room lifecycle.
3. Complete group administration, invitation lifecycle and custom-role permission enforcement.
4. Connect announcements, polls, events and notifications to persistent group-scoped data.
5. Connect tasks, shared files, notes and workspace permissions to group membership.
6. Implement true community-to-subgroup hierarchy and moderation.
7. Add consent-controlled AI assistance, automation and analytics; never transmit private message content to an external AI service without explicit user consent.
8. Run Android unit, integration, instrumentation, migration, security, performance and physical-device tests.
9. Qualify the signed APK/AAB, verify signing identity and release workflow, then request approval for release.

## Acceptance gates

- One canonical database schema and RPC contract; clean install and legacy upgrade both pass.
- All privileged operations enforce the same server-side role and membership policy.
- Group calls work with at least three real accounts/devices, including audio/video, reject, leave, reconnect, background/foreground and audio-route changes.
- Announcements, polls, events, notifications and workspace objects persist and synchronize across devices.
- Existing 2.8.24 visual patterns and current chat/navigation behavior regress cleanly.
- No release is called production-ready until automated CI and physical-device checks pass and the signed artifact is verified.

## Current status

This document records the integration plan and blockers. It does not claim that any feature is implemented, that migrations have been applied, or that tests/builds/release qualification have passed.
