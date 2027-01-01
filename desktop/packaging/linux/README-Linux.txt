VÆLITH 1.2.0 «نيون» — Linux Desktop Edition (x86_64)
====================================================

100% Offline-First Arabic/RTL Knowledge Studio & SQLCipher Encrypted Vault.
Zero cloud accounts, zero telemetry, zero external network calls.

Included Linux Packages
-----------------------
1. Vaelith-1.2.0-Neon-x86_64.AppImage
   - Universal portable image for Ubuntu, Fedora, Arch, Mint, Pop!_OS, openSUSE, NixOS, etc.
   - Run:
       chmod +x Vaelith-1.2.0-Neon-x86_64.AppImage
       ./Vaelith-1.2.0-Neon-x86_64.AppImage
   - Optional Portable Vault Mode: create an empty `portable.flag` file beside the `.AppImage`
     to store encrypted vault data inside `./VaelithData/`.

2. vaelith_1.2.0_amd64.deb (Debian / Ubuntu / Linux Mint / Pop!_OS / Zorin)
   - Install:
       sudo apt install ./vaelith_1.2.0_amd64.deb

3. vaelith-1.2.0-1.x86_64.rpm (Fedora / RHEL / openSUSE / Nobara)
   - Install:
       sudo dnf install ./vaelith-1.2.0-1.x86_64.rpm

4. vaelith-v1.2.0-linux-x64-portable.tar.gz (Arch / Generic Linux / USB)
   - Extract and run:
       tar -xzf vaelith-v1.2.0-linux-x64-portable.tar.gz
       cd vaelith-v1.2.0-linux-x64-portable
       ./vaelith.sh
   - To add a launcher entry and `.vaelith` / `.mori` file associations:
       ./install-desktop-entry.sh

Data & Security Paths
---------------------
- Standard Vault Data : ${XDG_DATA_HOME:-$HOME/.local/share}/vaelith  (permissions 0700)
- Portable Vault Data : <AppDir>/VaelithData  (when `portable.flag` exists)
- Key Protection      : FreeDesktop Secret Service (GNOME Keyring / KWallet via libsecret)
                        or PIN-protected PBKDF2-HMAC-SHA256 keyfile (`vault.key.pin`).
- Backups (.mori) & Portable Notes (.vaelith): 100% cross-compatible with Android & Windows 11.

Optional System Enhancements
----------------------------
- Native file dialogs : zenity (GNOME/XFCE) or kdialog (KDE Plasma)
- Notifications       : notify-send (libnotify)
- Audio playback      : ffplay (ffmpeg), mpv, or gst-play-1.0 for .m4a/.mp3/.aac
- Offline read-aloud  : speech-dispatcher (spd-say) or espeak-ng
