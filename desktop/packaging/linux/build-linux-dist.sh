#!/usr/bin/env bash
set -euo pipefail

VERSION="1.2.0"
SKIP_GRADLE=0

for arg in "$@"; do
  case "$arg" in
    --skip-gradle)
      SKIP_GRADLE=1
      ;;
    -*)
      echo "Unknown option: $arg" >&2
      exit 2
      ;;
    *)
      VERSION="$arg"
      ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../../.." && pwd)"
ICON_FILE="${REPO_ROOT}/desktop/src/main/resources/icons/vaelith_a1_256.png"
DESKTOP_FILE="${SCRIPT_DIR}/io.github.moryjin.Vaelith.desktop"
MIME_FILE="${SCRIPT_DIR}/vaelith-mime.xml"
METAINFO_FILE="${SCRIPT_DIR}/io.github.moryjin.Vaelith.metainfo.xml"
README_FILE="${SCRIPT_DIR}/README-Linux.txt"
INSTALL_HELPER="${SCRIPT_DIR}/install-desktop-entry.sh"

BUILD_ROOT="${REPO_ROOT}/desktop/build/linux-packaging"
OUT_DIR="${REPO_ROOT}/desktop/build/release-assets-linux"

APPIMAGETOOL_VERSION="1.9.1"
APPIMAGETOOL_URL="${APPIMAGETOOL_URL:-https://github.com/AppImage/appimagetool/releases/download/${APPIMAGETOOL_VERSION}/appimagetool-x86_64.AppImage}"
APPIMAGETOOL_SHA256="${APPIMAGETOOL_SHA256:-ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0}"

if [[ "$SKIP_GRADLE" -eq 0 ]]; then
  echo "==> Building standalone Compose Desktop app-image via :desktop:createDistributable..."
  (cd "$REPO_ROOT" && ./gradlew :desktop:createDistributable --no-daemon)
fi

APP_IMAGE_BASE="${REPO_ROOT}/desktop/build/compose/binaries/main/app"
APP_IMAGE=""
if [[ -d "${APP_IMAGE_BASE}/vaelith" ]]; then
  APP_IMAGE="${APP_IMAGE_BASE}/vaelith"
elif [[ -d "${APP_IMAGE_BASE}/Vaelith" ]]; then
  APP_IMAGE="${APP_IMAGE_BASE}/Vaelith"
else
  echo "Error: Compose distributable directory not found under ${APP_IMAGE_BASE}" >&2
  ls -la "${APP_IMAGE_BASE}" >&2 || true
  exit 1
fi

LAUNCHER_NAME=""
if [[ -x "${APP_IMAGE}/bin/vaelith" ]]; then
  LAUNCHER_NAME="vaelith"
elif [[ -x "${APP_IMAGE}/bin/Vaelith" ]]; then
  LAUNCHER_NAME="Vaelith"
else
  echo "Error: Executable launcher not found inside ${APP_IMAGE}/bin" >&2
  ls -la "${APP_IMAGE}/bin" >&2 || true
  exit 1
fi

echo "==> Using app-image: ${APP_IMAGE} (launcher: ${LAUNCHER_NAME})"

rm -rf "$BUILD_ROOT" "$OUT_DIR"
mkdir -p "$BUILD_ROOT" "$OUT_DIR"

# -----------------------------------------------------------------------------
# 1. Portable tar.gz archive (works on Arch, NixOS, generic distros, USB drives)
# -----------------------------------------------------------------------------
echo "==> Packaging portable tar.gz..."
PORTABLE_NAME="vaelith-v${VERSION}-linux-x64-portable"
PORTABLE_STAGE="${BUILD_ROOT}/portable/${PORTABLE_NAME}"
mkdir -p "${PORTABLE_STAGE}/app"
cp -a "${APP_IMAGE}/." "${PORTABLE_STAGE}/app/"
if [[ "${LAUNCHER_NAME}" != "vaelith" && ! -e "${PORTABLE_STAGE}/app/bin/vaelith" ]]; then
  ln -s "${LAUNCHER_NAME}" "${PORTABLE_STAGE}/app/bin/vaelith"
fi
touch "${PORTABLE_STAGE}/portable.flag"
cp -f "$ICON_FILE" "${PORTABLE_STAGE}/vaelith.png"
cp -f "$MIME_FILE" "${PORTABLE_STAGE}/vaelith-mime.xml"
cp -f "$README_FILE" "${PORTABLE_STAGE}/README-Linux.txt"
cp -f "$INSTALL_HELPER" "${PORTABLE_STAGE}/install-desktop-entry.sh"
chmod 0755 "${PORTABLE_STAGE}/install-desktop-entry.sh"

cat > "${PORTABLE_STAGE}/vaelith.sh" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
export VAELITH_PORTABLE_DIR="$SCRIPT_DIR"
exec "$SCRIPT_DIR/app/bin/vaelith" "$@"
EOF
chmod 0755 "${PORTABLE_STAGE}/vaelith.sh"

tar -C "${BUILD_ROOT}/portable" -czf "${OUT_DIR}/${PORTABLE_NAME}.tar.gz" "${PORTABLE_NAME}"

# -----------------------------------------------------------------------------
# 2. Debian / Ubuntu .deb package
# -----------------------------------------------------------------------------
echo "==> Packaging .deb..."
DEB_STAGE="${BUILD_ROOT}/deb"
mkdir -p \
  "${DEB_STAGE}/DEBIAN" \
  "${DEB_STAGE}/opt/vaelith" \
  "${DEB_STAGE}/usr/bin" \
  "${DEB_STAGE}/usr/share/applications" \
  "${DEB_STAGE}/usr/share/icons/hicolor/256x256/apps" \
  "${DEB_STAGE}/usr/share/mime/packages" \
  "${DEB_STAGE}/usr/share/metainfo"

cp -a "${APP_IMAGE}/." "${DEB_STAGE}/opt/vaelith/"
ln -s "/opt/vaelith/bin/${LAUNCHER_NAME}" "${DEB_STAGE}/usr/bin/vaelith"
cp -f "$DESKTOP_FILE" "${DEB_STAGE}/usr/share/applications/io.github.moryjin.Vaelith.desktop"
cp -f "$ICON_FILE" "${DEB_STAGE}/usr/share/icons/hicolor/256x256/apps/vaelith.png"
cp -f "$MIME_FILE" "${DEB_STAGE}/usr/share/mime/packages/vaelith-mime.xml"
cp -f "$METAINFO_FILE" "${DEB_STAGE}/usr/share/metainfo/io.github.moryjin.Vaelith.metainfo.xml"

INSTALLED_SIZE_KB="$(du -sk "${DEB_STAGE}/opt" "${DEB_STAGE}/usr" | awk '{s+=$1} END {print s}')"

cat > "${DEB_STAGE}/DEBIAN/control" <<EOF
Package: vaelith
Version: ${VERSION}
Section: utils
Priority: optional
Architecture: amd64
Installed-Size: ${INSTALLED_SIZE_KB}
Maintainer: Moryjin <moryjin@users.noreply.github.com>
Homepage: https://github.com/Moryjin/Vaelith
Depends: libc6, libx11-6, libxext6, libxi6, libxrender1, libxtst6, libfreetype6, libfontconfig1, libgl1, libasound2 | libasound2t64
Recommends: libsecret-1-0, zenity | kdialog, libnotify-bin, ffmpeg | mpv
Description: Vaelith ${VERSION} Neon - Offline-First Arabic/RTL Knowledge Studio & SQLCipher Vault
 100% offline-first Arabic/RTL knowledge workspace with encrypted SQLCipher vault,
 markdown editor, PDF reader and ink annotator, knowledge graph, focus studio,
 and cross-platform compatibility with Android and Windows 11.
EOF
chmod 0644 "${DEB_STAGE}/DEBIAN/control"

cat > "${DEB_STAGE}/DEBIAN/postinst" <<'EOF'
#!/bin/sh
set -e
command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database /usr/share/applications || true
command -v update-mime-database >/dev/null 2>&1 && update-mime-database /usr/share/mime || true
command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -f -t /usr/share/icons/hicolor || true
exit 0
EOF
chmod 0755 "${DEB_STAGE}/DEBIAN/postinst"

cat > "${DEB_STAGE}/DEBIAN/postrm" <<'EOF'
#!/bin/sh
set -e
command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database /usr/share/applications || true
command -v update-mime-database >/dev/null 2>&1 && update-mime-database /usr/share/mime || true
command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -f -t /usr/share/icons/hicolor || true
exit 0
EOF
chmod 0755 "${DEB_STAGE}/DEBIAN/postrm"

dpkg-deb --build --root-owner-group "$DEB_STAGE" "${OUT_DIR}/vaelith_${VERSION}_amd64.deb"

# -----------------------------------------------------------------------------
# 3. Fedora / RHEL / openSUSE .rpm package
# -----------------------------------------------------------------------------
echo "==> Packaging .rpm..."
RPM_TOP="${BUILD_ROOT}/rpmbuild"
RPM_SPEC="${RPM_TOP}/SPECS/vaelith.spec"
mkdir -p "${RPM_TOP}"/{BUILD,RPMS,SOURCES,SPECS,SRPMS}

cat > "$RPM_SPEC" <<'EOF'
%global debug_package %{nil}
%global __os_install_post %{nil}
AutoReqProv: no

Name:           vaelith
Version:        %{vaelith_version}
Release:        1
Summary:        Offline-First Arabic/RTL Knowledge Studio and SQLCipher Vault
License:        MIT
URL:            https://github.com/Moryjin/Vaelith
BuildArch:      x86_64
Requires:       libX11.so.6()(64bit)
Requires:       libXext.so.6()(64bit)
Requires:       libXi.so.6()(64bit)
Requires:       libXrender.so.1()(64bit)
Requires:       libXtst.so.6()(64bit)
Requires:       libfreetype.so.6()(64bit)
Requires:       libfontconfig.so.1()(64bit)
Requires:       libasound.so.2()(64bit)
Recommends:     libsecret-1.so.0()(64bit)

%description
Vaelith %{vaelith_version} Neon is a 100% offline-first Arabic/RTL knowledge studio,
markdown workspace, PDF reader and ink annotator, knowledge graph, focus
studio, and AES-256 SQLCipher encrypted vault.

%install
mkdir -p %{buildroot}/opt/vaelith
mkdir -p %{buildroot}/usr/bin
mkdir -p %{buildroot}/usr/share/applications
mkdir -p %{buildroot}/usr/share/icons/hicolor/256x256/apps
mkdir -p %{buildroot}/usr/share/mime/packages
mkdir -p %{buildroot}/usr/share/metainfo
cp -a "%{vaelith_app_image}/." %{buildroot}/opt/vaelith/
ln -s "/opt/vaelith/bin/%{vaelith_launcher}" %{buildroot}/usr/bin/vaelith
cp -f "%{vaelith_desktop}" %{buildroot}/usr/share/applications/io.github.moryjin.Vaelith.desktop
cp -f "%{vaelith_icon}" %{buildroot}/usr/share/icons/hicolor/256x256/apps/vaelith.png
cp -f "%{vaelith_mime}" %{buildroot}/usr/share/mime/packages/vaelith-mime.xml
cp -f "%{vaelith_metainfo}" %{buildroot}/usr/share/metainfo/io.github.moryjin.Vaelith.metainfo.xml

%post
command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database /usr/share/applications || :
command -v update-mime-database >/dev/null 2>&1 && update-mime-database /usr/share/mime || :
command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -f -t /usr/share/icons/hicolor || :

%postun
command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database /usr/share/applications || :
command -v update-mime-database >/dev/null 2>&1 && update-mime-database /usr/share/mime || :
command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -f -t /usr/share/icons/hicolor || :

%files
/opt/vaelith
/usr/bin/vaelith
/usr/share/applications/io.github.moryjin.Vaelith.desktop
/usr/share/icons/hicolor/256x256/apps/vaelith.png
/usr/share/mime/packages/vaelith-mime.xml
/usr/share/metainfo/io.github.moryjin.Vaelith.metainfo.xml
EOF

rpmbuild -bb --target x86_64 \
  --define "_topdir ${RPM_TOP}" \
  --define "vaelith_version ${VERSION}" \
  --define "vaelith_app_image ${APP_IMAGE}" \
  --define "vaelith_launcher ${LAUNCHER_NAME}" \
  --define "vaelith_desktop ${DESKTOP_FILE}" \
  --define "vaelith_icon ${ICON_FILE}" \
  --define "vaelith_mime ${MIME_FILE}" \
  --define "vaelith_metainfo ${METAINFO_FILE}" \
  "$RPM_SPEC"
cp -f "${RPM_TOP}/RPMS/x86_64/vaelith-${VERSION}-1.x86_64.rpm" "${OUT_DIR}/vaelith-${VERSION}-1.x86_64.rpm"

# -----------------------------------------------------------------------------
# 4. Universal x86_64 AppImage
# -----------------------------------------------------------------------------
echo "==> Packaging .AppImage..."
APPDIR="${BUILD_ROOT}/Vaelith.AppDir"
mkdir -p \
  "${APPDIR}/usr/lib/vaelith" \
  "${APPDIR}/usr/bin" \
  "${APPDIR}/usr/share/icons/hicolor/256x256/apps" \
  "${APPDIR}/usr/share/metainfo"

cp -a "${APP_IMAGE}/." "${APPDIR}/usr/lib/vaelith/"
ln -s "../lib/vaelith/bin/${LAUNCHER_NAME}" "${APPDIR}/usr/bin/vaelith"
cp -f "$DESKTOP_FILE" "${APPDIR}/io.github.moryjin.Vaelith.desktop"
cp -f "$ICON_FILE" "${APPDIR}/vaelith.png"
cp -f "$ICON_FILE" "${APPDIR}/.DirIcon"
cp -f "$ICON_FILE" "${APPDIR}/usr/share/icons/hicolor/256x256/apps/vaelith.png"
cp -f "$METAINFO_FILE" "${APPDIR}/usr/share/metainfo/io.github.moryjin.Vaelith.metainfo.xml"

cat > "${APPDIR}/AppRun" <<EOF
#!/usr/bin/env bash
set -euo pipefail
HERE="\$(dirname "\$(readlink -f "\$0")")"
exec "\$HERE/usr/lib/vaelith/bin/${LAUNCHER_NAME}" "\$@"
EOF
chmod 0755 "${APPDIR}/AppRun"

TOOLS_CACHE="${REPO_ROOT}/desktop/build/linux-tools-cache"
mkdir -p "$TOOLS_CACHE"
APPIMAGETOOL_BIN="${TOOLS_CACHE}/appimagetool-${APPIMAGETOOL_VERSION}-x86_64.AppImage"

if [[ ! -f "$APPIMAGETOOL_BIN" ]]; then
  echo "==> Downloading appimagetool ${APPIMAGETOOL_VERSION}..."
  curl -fsSL "$APPIMAGETOOL_URL" -o "$APPIMAGETOOL_BIN"
fi

echo "${APPIMAGETOOL_SHA256}  ${APPIMAGETOOL_BIN}" | sha256sum -c -
chmod 0755 "$APPIMAGETOOL_BIN"

ARCH=x86_64 "$APPIMAGETOOL_BIN" --appimage-extract-and-run --no-appstream \
  "$APPDIR" "${OUT_DIR}/Vaelith-${VERSION}-Neon-x86_64.AppImage"
chmod 0755 "${OUT_DIR}/Vaelith-${VERSION}-Neon-x86_64.AppImage"

# -----------------------------------------------------------------------------
# 5. Checksums
# -----------------------------------------------------------------------------
echo "==> Generating SHA256SUMS-linux.txt..."
(
  cd "$OUT_DIR"
  sha256sum \
    "Vaelith-${VERSION}-Neon-x86_64.AppImage" \
    "vaelith_${VERSION}_amd64.deb" \
    "vaelith-${VERSION}-1.x86_64.rpm" \
    "${PORTABLE_NAME}.tar.gz" > SHA256SUMS-linux.txt
)

ls -lh "$OUT_DIR"
cat "${OUT_DIR}/SHA256SUMS-linux.txt"
