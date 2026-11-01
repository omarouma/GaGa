# Revoking the exposed Firebase Admin SDK key

## What leaked

The file `oumagachat-firebase-adminsdk-fbsvc-9d8a3e2b63.json` is a **Firebase
Admin SDK service-account credential** for project `oumagachat`
(project number `545448312835`). It contains a private RSA key.

A service account with the Firebase Admin SDK role bypasses **all** security
rules: it can read and write every Firestore document, every Realtime Database
node, every Cloud Storage object, mint custom auth tokens for any user, and send
push notifications to any device. This is the highest-severity item in the whole
review. Treat the key as compromised from the moment it was shared.

## Status: still active (verified 2026-11-01)

The key was tested against Google's OAuth endpoint and **still mints a valid
access token**, so it has not been revoked yet. The token carries the
`cloud-platform` and `firebase` scopes but the account is low-privilege for
infrastructure: it is denied on the Firebase Hosting API and the API Keys API is
disabled for the project. Its real power is the Admin SDK surface — Firestore,
Realtime Database, custom auth tokens and FCM — which is exactly what the
`supabase/functions/firebase-token` edge function uses it for.

**Consequence:** revoking the key will break that edge function until a
replacement key is installed. Do the rotation in this order:

1. Create a new key on the same service account.
2. Update the `FIREBASE_PRIVATE_KEY` / `FIREBASE_CLIENT_EMAIL` secrets on the
   Supabase project so `firebase-token` uses the new key.
3. Deploy the edge function and confirm sign-in still works.
4. **Then** delete the old key `9d8a3e2b63…`.

Deleting first would take Firebase sign-in down.

## Why this cannot be done from this sandbox

The sandbox has no Google credentials:

```
$ which gcloud firebase        # nothing
$ ls ~/.config/gcloud          # absent
$ env | grep -E 'GOOGLE_|FIREBASE_'   # empty
```

Only GitHub (`gh`) is authenticated here. Revocation therefore requires the
project owner to act. Everything below is exact and copy-pasteable.

## Step 1 — Disable the key immediately (2 minutes)

1. Open <https://console.cloud.google.com/iam-admin/serviceaccounts?project=oumagachat>
2. Find the service account whose email starts with
   `firebase-adminsdk-fbsvc@oumagachat.iam.gserviceaccount.com`.
3. Open it → **Keys** tab.
4. Find the key whose ID begins **`9d8a3e2b63`** (the filename suffix).
5. Click the bin icon → confirm **Delete**.

Deletion is immediate and irreversible. Any process still using that key starts
failing with `invalid_grant` within minutes.

> If you would rather rotate than delete, create a new key first, deploy it to
> your backend, then delete the old one. Either way the old key must die.

## Step 2 — Check for abuse

The key was distributed in a chat upload, so assume it may have been used.

1. **Audit logs** — <https://console.cloud.google.com/logs/query?project=oumagachat>
   Query for the service account:

   ```
   protoPayload.authenticationInfo.principalEmail="firebase-adminsdk-fbsvc@oumagachat.iam.gserviceaccount.com"
   ```

   Look for activity from unexpected IPs or at unexpected times.

2. **Firebase Auth users** — <https://console.firebase.google.com/project/oumagachat/authentication/users>
   Check for accounts you did not create.

3. **Firestore / RTDB** — look for unexpected collections, nodes, or mass deletes.

4. **Cloud Storage** — <https://console.cloud.google.com/storage/browser?project=oumagachat>
   Check the `gaga-app-releases` bucket for replaced or injected APKs. This
   matters because the website redirects downloads there.

## Step 3 — Reduce the blast radius permanently

1. **Stop using service-account JSON keys.** Prefer Workload Identity
   Federation, or attach the service account to the runtime (Cloud Run / GCE)
   so no key file exists at all.
2. **Least privilege.** If you must keep a key, create a dedicated service
   account with only the roles the backend actually needs — not
   `roles/owner` or `roles/editor`, and ideally not blanket
   `roles/firebase.admin`.
3. **Organisation policy.** Enforce
   `iam.disableServiceAccountKeyCreation` at the org level once your workloads
   no longer need keys.

## Step 4 — Purge the file everywhere

```bash
# from a clone of the repo
git log --all --oneline -- '*firebase-adminsdk*.json'
```

If the file was ever committed, deleting it in a later commit is **not** enough —
it stays in history. Use `git filter-repo` (or BFG) to strip it, then force-push
and ask every collaborator to re-clone. Rotating the key is what actually makes
you safe; history rewriting only stops future leaks.

Also delete the uploaded copies from any chat, ticket, drive, or email thread.

## Step 5 — Prevent recurrence

Add a pre-commit guard so a service-account JSON can never be staged again:

```bash
# .git/hooks/pre-commit
if git diff --cached --name-only | grep -qiE 'firebase-adminsdk|serviceaccount.*\.json'; then
  echo "Refusing to commit a service-account key." >&2
  exit 1
fi
```

And add to `.gitignore`:

```
*firebase-adminsdk*.json
*service-account*.json
```

## Verification

After deleting the key, confirm it is dead. Any backend still holding the old
key will log `invalid_grant: Invalid JWT Signature` or `account not found` on
its next call. You can also confirm in the Cloud console that the key ID
`9d8a3e2b63…` no longer appears under the service account's **Keys** tab.

## Note on the Android app

The Android app does **not** use this key. It ships only the Supabase `anon`
key and the public `google-services.json` client config, both of which are
designed to be public. Revoking the Admin key does not break the app.
