# Proving ownership of `gagachat.app` in Play Console (ADI)

Play Console's **Digital Asset Links / ADI** card is blocking the `gagachat.app`
domain claim. It is *not* a signing error and it is *not* a Play App Signing
error. It is a one-off proof that you hold the private key behind a specific
public certificate.

## What Play Console is asking for

The card reads:

> **Sign and upload an APK** — To finish proving ownership of `gagachat.app`,
> sign an APK with the private key that corresponds to the public key you
> provided, and upload the APK. The APK you upload is used only for the purpose
> of verifying your private key. You do not need to upload the actual APK that
> you distribute.

with

| Field | Value |
|---|---|
| Domain | `gagachat.app` |
| Public key fingerprint (SHA-256) | `AB:1B:98:41:77:9B:2B:CF:D6:55:A4:69:04:CA:77:35:35:54:14:F2:B0:84:2D:69:09:81:BF:68:D6:20:20:E9` |
| Account snippet | starts `CBXYJ4KZOLZY6…` (unique to your Google account) |

### The important distinction

There are **three different certificates** in play, and conflating them is what
made this look like a "signing identity mismatch":

| Certificate | SHA-256 | What it is | Where it is used |
|---|---|---|---|
| **ADI key** | `AB:1B:98:41:…:20:E9` | The key you registered as the domain owner | Only for this ownership proof |
| **Upload key** | `DD:6B:6F:16:…:AF:13` | `CN=GaGa Chat, O=GaGa, L=Dhaka, C=BD` | Signs the APK/AAB you upload to Play |
| **Debug key** | `D8:C4:C3:EE:…:DD:B8` | `CN=Android Debug, O=Google Inc.` | Local debug builds only — never publish |

The distributed APK (`GaGa-2.8.20-release.apk`, sha256
`fa67ccedf78027115e2c037fca4cd3360cbaf5544633532598f29c2db7866d5c`) is correctly
signed with the **upload key**. That is not a defect. The only missing step is
the ADI proof APK, which must be signed with the **ADI key**.

If you no longer have the private key for `AB:1B:98:41:…`, do not try to fake it:
delete the pending domain claim in Play Console and re-register `gagachat.app`,
which issues a fresh fingerprint you do control.

## Step-by-step

1. **Get the exact snippet.** In Play Console open the "Sign and upload an APK"
   dialog and copy the whole snippet. It is longer than it looks on a narrow
   screen — copy it with the copy button, never retype it.

2. **Paste it into the repository file.**

   ```
   android-native/app/src/adiProof/assets/adi-registration.properties
   ```

   Replace the single line `PASTE_THE_ADI_SNIPPET_HERE` with the snippet. Keep
   the `#` comment lines above it; they are ignored by the parser. The file must
   contain the snippet as the last non-comment line, with no quotes, no spaces
   and no line breaks.

3. **Build the proof APK** with the opt-in flag and the ADI keystore:

   ```bash
   cd android-native
   ./gradlew :app:assembleRelease -Pgaga.adiProof=true \
     -PGAGA_RELEASE_STORE_FILE=/secure/adi-upload.jks \
     -PGAGA_RELEASE_STORE_PASSWORD=… \
     -PGAGA_RELEASE_KEY_ALIAS=… \
     -PGAGA_RELEASE_KEY_PASSWORD=…
   ```

   The build runs `verifyAdiRegistration` first and **fails** if the placeholder
   is still present, so you cannot accidentally upload a useless APK.

4. **Confirm the signature is the ADI key**, not the upload key:

   ```bash
   apksigner verify --print-certs \
     app/build/outputs/apk/release/app-release.apk | grep SHA-256
   ```

   The digest must be `AB:1B:98:41:…:20:E9`. If it is `DD:6B:6F:16:…`, you
   signed with the wrong keystore — rebuild.

5. **Upload** that APK to the same Play Console card. Android verifies the
   signature and the domain claim clears, usually within minutes.

6. **Delete the proof APK** from your machine afterwards. It is a throw-away
   artefact and should never be distributed.

## Why this is safe

The proof APK is only a signature carrier. It is never served to users, never
uploaded as a release, and contains no user data. The `gaga.adiProof` flag keeps
`adi-registration.properties` out of every normal build, so the snippet never
ships to production.

## After the claim clears

`hosting/public/.well-known/assetlinks.json` already lists all three
fingerprints, so App Links (`https://gagachat.app/chat/...` opening the app)
will verify as soon as the domain claim is approved and the file is deployed:

```bash
firebase deploy --only hosting
```

Verify with Google's own checker:

```
https://developers.google.com/digital-asset-links/tools/generator
```
