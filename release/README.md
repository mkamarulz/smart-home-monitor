# Release APKs

This folder contains the pre-built APK artifact ready for testing and side-loading.

- **File**: `SmartHomeMonitor-v1.0-debug.apk`
- **Checksum**: `SHA256SUMS.txt`
- **Signing**: Debug-signed (`debug.keystore`) for direct testing and installation without an upload keystore.

## Publishing Signed Release APKs via GitHub Actions CD

Push a version tag (for example `v1.0.0`) or manually trigger the **Android CD Release** workflow in GitHub Actions:

```bash
git tag v1.0.0
git push origin v1.0.0
```

To produce a production **release-signed** APK automatically, add these three repository secrets in **GitHub → Settings → Secrets and variables → Actions**:

| Secret | Description |
|---|---|
| `KEYSTORE_BASE64` | Base64-encoded contents of `my-upload-key.jks` (`base64 -w 0 my-upload-key.jks`) |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password for alias `upload` |

If those secrets are not configured, the CD workflow falls back to building a debug-signed APK and still publishes the GitHub Release with `SHA256SUMS.txt` and `apk-analysis.json`.
