# Releasing KATTAPPA

A release is a git tag `vX.Y.Z`. GitHub Actions builds, tests and signs the APK, refuses to publish it if the signing key is wrong, and attaches two files to a GitHub release:

- `kattappa-X.Y.Z.apk`
- `kattappa-X.Y.Z.apk.sha256`

Phones running KATTAPPA check that repository's latest release once a day. When a newer version appears, they download it, verify the checksum, package name, version and signing key, then install it.

## One-time setup (when the GitHub repository exists)

Set four repository secrets from the build PC. Run these from the project folder with the GitHub CLI signed in. They read the key and password from local files, so nothing is typed or printed:

```bash
base64 -w0 "D:/Hemang/Docs/Mine/Keys/KATTAPPA/kattappa-release.jks" | gh secret set KATTAPPA_KEYSTORE_BASE64
grep '^storePassword=' keystore.properties | cut -d= -f2- | tr -d '\n' | gh secret set KATTAPPA_KEYSTORE_PASSWORD
gh secret set KATTAPPA_KEY_ALIAS --body kattappa
grep '^keyPassword=' keystore.properties | cut -d= -f2- | tr -d '\n' | gh secret set KATTAPPA_KEY_PASSWORD
```

Both workflows first run `bash tools/fetch-sherpa.sh`, which downloads the pinned sherpa-onnx libraries and refuses them if the checksum differs.

The release workflow builds with `-Pkattappa.updateRepo=<this repository>`, so released apps check the repository that built them. Nothing needs editing.

## Each release

1. In `gradle.properties`, raise `kattappa.versionName` (for example `0.1.0` → `0.2.0`). The version code follows automatically (X·10000 + Y·100 + Z) and must always increase.
2. Add a `## [X.Y.Z] - YYYY-MM-DD` section to `CHANGELOG.md`. It becomes the release notes that the app shows.
3. Commit, then tag and push:

   ```bash
   git commit -am "release: X.Y.Z"
   git tag vX.Y.Z
   git push origin main vX.Y.Z
   ```

4. Watch the **Release** workflow. It fails without publishing if:
   - the tag doesn't match `kattappa.versionName`
   - the signing secrets are missing
   - a test fails
   - the APK isn't signed with the key whose fingerprint is `kattappa.releaseCertSha256`

## The signing key

| What | Where |
|---|---|
| Key file | `D:\Hemang\Docs\Mine\Keys\KATTAPPA\kattappa-release.jks` (PKCS12, RSA 4096, valid 30 years, alias `kattappa`) |
| Password | `keystore.properties` in the project folder (git-ignored) |
| Public fingerprint | `kattappa.releaseCertSha256` in `gradle.properties` |

**Back up the key file and the password together, somewhere off this PC** (for example an encrypted USB stick and a password manager). Without them:

- No new version can be installed over an existing one.
- Phones would have to uninstall KATTAPPA, losing their settings, and install a build signed with a new key.
- The pinned fingerprint in `gradle.properties` would also have to change.

Google's Android developer verification is expected to reach India in 2027. It ties the package name `com.kattappa.assistant` and this key to a verified developer, so register both before then.

## Testing the updater locally (debug builds)

`tools/fake-github/server.py` imitates GitHub's "latest release" API. See the docstring at the top of the file for the commands. `--tamper` serves a corrupted APK, which the app must refuse. Debug builds allow plain-HTTP traffic to `localhost` only, for this test.
