#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_BIN="${SCRIPT_DIR}/vaelith.sh"
ICON_SRC="${SCRIPT_DIR}/vaelith.png"
MIME_SRC="${SCRIPT_DIR}/vaelith-mime.xml"

if [[ ! -x "$APP_BIN" ]]; then
  echo "Error: vaelith.sh not found next to install-desktop-entry.sh" >&2
  exit 1
fi

DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
APPS_DIR="${DATA_HOME}/applications"
ICONS_DIR="${DATA_HOME}/icons/hicolor/256x256/apps"
MIME_DIR="${DATA_HOME}/mime/packages"

mkdir -p "$APPS_DIR" "$ICONS_DIR" "$MIME_DIR"

if [[ -f "$ICON_SRC" ]]; then
  cp -f "$ICON_SRC" "${ICONS_DIR}/vaelith.png"
fi

if [[ -f "$MIME_SRC" ]]; then
  cp -f "$MIME_SRC" "${MIME_DIR}/vaelith-mime.xml"
fi

ESCAPED_EXEC="${APP_BIN//\\/\\\\}"
ESCAPED_EXEC="${ESCAPED_EXEC//\"/\\\"}"

cat > "${APPS_DIR}/io.github.moryjin.Vaelith.desktop" <<EOF
[Desktop Entry]
Version=1.0
Type=Application
Name=Vaelith
Name[ar]=فاليث
GenericName=Encrypted Knowledge Studio
GenericName[ar]=استوديو المعرفة المشفّر
Comment=Offline-First Arabic/RTL Knowledge Studio and SQLCipher Vault
Comment[ar]=استوديو كتابة ومعرفة محلي بالكامل مع خزنة مشفّرة
Exec="${ESCAPED_EXEC}" %U
Icon=vaelith
Terminal=false
Categories=Office;Utility;
MimeType=application/pdf;application/vnd.openxmlformats-officedocument.wordprocessingml.document;text/markdown;text/plain;application/x-vaelith-note;application/x-vaelith-vault;
StartupNotify=true
StartupWMClass=com-moryjin-vaelith-desktop-app-MainKt
Keywords=notes;vault;arabic;rtl;pdf;markdown;offline;encrypted;vaelith;
EOF

command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database "$APPS_DIR" || true
command -v update-mime-database >/dev/null 2>&1 && update-mime-database "${DATA_HOME}/mime" || true
command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -f -t "${DATA_HOME}/icons/hicolor" || true

echo "Vaelith desktop entry and MIME types installed to ${DATA_HOME}"
