# VÆLITH Flatpak Starter Recipe

This starter manifest repackages the published `vaelith-v1.2.0-linux-x64-portable.tar.gz`
release archive into a sandboxed Flatpak (`io.github.moryjin.Vaelith`) with **zero network access**
(`--share=network` is intentionally omitted to guarantee 100% offline-first runtime).

## Build Locally

1. Update `sha256: REPLACE_WITH_RELEASE_SHA256` in `io.github.moryjin.Vaelith.yml` using `SHA256SUMS-linux.txt` from the GitHub Release.
2. Install the Freedesktop 24.08 SDK/Platform:
   ```bash
   flatpak install flathub org.freedesktop.Platform//24.08 org.freedesktop.Sdk//24.08
   ```
3. Build and install:
   ```bash
   flatpak-builder --user --install --force-clean build-dir io.github.moryjin.Vaelith.yml
   flatpak run io.github.moryjin.Vaelith
   ```
