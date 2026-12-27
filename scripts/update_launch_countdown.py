#!/usr/bin/env python3
"""Updates docs/images/vaelith-launch-countdown.svg and README countdown badges
toward the VÆLITH 1.2 "NEON" public launch (2026-12-30T01:10:00+02:00).
Zero external dependencies (Python 3 stdlib only).
"""

from __future__ import annotations

import argparse
import datetime as dt
import math
import pathlib
import re
import xml.etree.ElementTree as ET

LAUNCH_UTC = dt.datetime(2026, 12, 29, 23, 10, 0, tzinfo=dt.timezone.utc)  # 2026-12-30 01:10 UTC+2
ROOT = pathlib.Path(__file__).resolve().parent.parent
SVG_PATH = ROOT / "docs" / "images" / "vaelith-launch-countdown.svg"
README_AR = ROOT / "README.md"
README_EN = ROOT / "README_EN.md"


def compute_state(now_utc: dt.datetime) -> dict[str, str]:
    diff_sec = int((LAUNCH_UTC - now_utc).total_seconds())
    if diff_sec <= 0:
        return {
            "digit": "LIVE",
            "digit_size": "46",
            "unit": "OUT NOW",
            "dot_color": "#5AD9A8",
            "eyebrow": "PUBLIC LAUNCH  ·  الإطلاق العلني المباشر",
            "headline": "تحديث VÆLITH 1.2 «NEON» متاح للتحميل الآن!",
            "sub": "Android &amp; Windows 11  ·  30 ديسمبر 2026 (Dec 30, 2026)  ·  حمّل النسخة الجديدة من GitHub Releases ↗",
            "cta": "تحميل VÆLITH 1.2 ↗",
            "badge": "Launch-v1.2_NEON_Live-5AD9A8",
            "alt_ar": "تحديث VÆLITH 1.2 NEON متاح الآن — 30 ديسمبر 2026",
            "alt_en": "VÆLITH 1.2 NEON is Live Now — December 30, 2026",
        }

    hours_left = math.ceil(diff_sec / 3600)
    if diff_sec < 86_400:
        h_str = f"{hours_left:02d}"
        ar_hour = (
            "ساعة واحدة"
            if hours_left == 1
            else "ساعتان"
            if hours_left == 2
            else f"{hours_left} ساعات"
            if 3 <= hours_left <= 10
            else f"{hours_left} ساعة"
        )
        return {
            "digit": h_str,
            "digit_size": "64",
            "unit": "HOUR LEFT" if hours_left == 1 else "HOURS LEFT",
            "dot_color": "#5AD9A8",
            "eyebrow": "FINAL HOURS  ·  الساعات الأخيرة قبل الإطلاق",
            "headline": f"باقي {ar_hour} على إطلاق VÆLITH 1.2 «NEON»",
            "sub": "Android &amp; Windows 11  ·  30 ديسمبر 2026 (Dec 30, 2026)  ·  اضغط لمشاهدة العدّاد المباشر بالثواني ↗",
            "cta": "العدّاد المباشر بالثواني ↗",
            "badge": f"Launch-{hours_left}h_Left_%C2%B7_Dec_30-A78BFA",
            "alt_ar": f"باقي {ar_hour} على إطلاق VÆLITH 1.2 NEON — 30 ديسمبر 2026",
            "alt_en": f"{hours_left} Hours Left to VÆLITH 1.2 NEON Launch — December 30, 2026",
        }

    days_left = diff_sec // 86_400
    # Clamp visual headline cleanly while preserving exact day count
    if days_left == 1:
        ar_day = "يوم واحد"
        unit = "DAY LEFT"
        en_badge = "1_Day_Left"
    elif days_left == 2:
        ar_day = "يومان"
        unit = "DAYS LEFT"
        en_badge = "2_Days_Left"
    elif 3 <= days_left <= 10:
        ar_day = f"{days_left} أيام"
        unit = "DAYS LEFT"
        en_badge = f"{days_left}_Days_Left"
    else:
        ar_day = f"{days_left} يوماً"
        unit = "DAYS LEFT"
        en_badge = f"{days_left}_Days_Left"

    return {
        "digit": f"{days_left:02d}",
        "digit_size": "64",
        "unit": unit,
        "dot_color": "#5AD9A8",
        "eyebrow": "PUBLIC LAUNCH COUNTDOWN  ·  العد التنازلي للإطلاق العلني",
        "headline": f"باقي {ar_day} على إطلاق VÆLITH 1.2 «NEON»",
        "sub": "Android &amp; Windows 11  ·  30 ديسمبر 2026 (Dec 30, 2026)  ·  اضغط لمشاهدة العدّاد المباشر بالثواني ↗",
        "cta": "العدّاد المباشر بالثواني ↗",
        "badge": f"Launch-{en_badge}_%C2%B7_Dec_30-A78BFA",
        "alt_ar": f"باقي {ar_day} على إطلاق VÆLITH 1.2 NEON — 30 ديسمبر 2026",
        "alt_en": f"{days_left} Days Left to VÆLITH 1.2 NEON Launch — December 30, 2026",
    }


def render_svg(st: dict[str, str]) -> str:
    return f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1280 184" width="1280" height="184" role="img" aria-label="{st['alt_en']}">
  <defs>
    <linearGradient id="cdBg" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#141229"/>
      <stop offset="52%" stop-color="#10101B"/>
      <stop offset="100%" stop-color="#1A1535"/>
    </linearGradient>
    <linearGradient id="cdBorder" x1="0%" y1="0%" x2="100%" y2="0%">
      <stop offset="0%" stop-color="#A78BFA" stop-opacity="0.85"/>
      <stop offset="50%" stop-color="#3B4066" stop-opacity="0.6"/>
      <stop offset="100%" stop-color="#5AD9A8" stop-opacity="0.7"/>
    </linearGradient>
    <linearGradient id="numBox" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#221D45"/>
      <stop offset="100%" stop-color="#15132B"/>
    </linearGradient>
  </defs>

  <rect width="1280" height="184" rx="18" fill="url(#cdBg)"/>
  <rect x="1.5" y="1.5" width="1277" height="181" rx="17" fill="none" stroke="url(#cdBorder)" stroke-width="1.5"/>

  <!-- Left Countdown Digit Slab -->
  <rect x="34" y="28" width="156" height="128" rx="16" fill="url(#numBox)" stroke="#A78BFA" stroke-opacity="0.55" stroke-width="1.25"/>
  <text x="112" y="106" text-anchor="middle" fill="#F2ECE4" font-family="Segoe UI, Helvetica Neue, Arial, sans-serif" font-size="{st['digit_size']}" font-weight="700" letter-spacing="2">{st['digit']}</text>
  <text x="112" y="138" text-anchor="middle" fill="#A78BFA" font-family="Segoe UI, Arial, sans-serif" font-size="13" font-weight="600" letter-spacing="2.4">{st['unit']}</text>

  <!-- Center Copy (Bilingual AR + EN) -->
  <circle cx="228" cy="54" r="5" fill="{st['dot_color']}"/>
  <text x="244" y="59" fill="{st['dot_color']}" font-family="Segoe UI, Arial, sans-serif" font-size="13" font-weight="700" letter-spacing="2">{st['eyebrow']}</text>

  <text x="224" y="104" fill="#F2ECE4" font-family="Segoe UI, Tahoma, Arial, sans-serif" font-size="30" font-weight="700">{st['headline']}</text>
  <text x="224" y="138" fill="#C9C6D6" font-family="Segoe UI, Tahoma, Arial, sans-serif" font-size="16" font-weight="500">{st['sub']}</text>

  <!-- Right Live Link Pill -->
  <rect x="1008" y="64" width="234" height="56" rx="28" fill="#A78BFA"/>
  <text x="1125" y="97" text-anchor="middle" fill="#0A0A12" font-family="Segoe UI, Tahoma, Arial, sans-serif" font-size="16" font-weight="700">{st['cta']}</text>
</svg>
"""


def update_readme_badge(path: pathlib.Path, badge_slug: str) -> None:
    if not path.is_file():
        return
    text = path.read_text(encoding="utf-8")
    updated = re.sub(
        r"https://img\.shields\.io/badge/Launch-[^\?\"']+\?",
        f"https://img.shields.io/badge/{badge_slug}?",
        text,
        count=1,
    )
    if updated != text:
        path.write_text(updated, encoding="utf-8", newline="\n")


def main() -> None:
    parser = argparse.ArgumentParser(description="Update VÆLITH 1.2 launch countdown SVG & README badges.")
    parser.add_argument("--now-iso", help="Override current UTC ISO timestamp for testing.")
    parser.add_argument("--dry-run", action="store_true", help="Validate without writing files.")
    args = parser.parse_args()

    now_utc = (
        dt.datetime.fromisoformat(args.now_iso.replace("Z", "+00:00")).astimezone(dt.timezone.utc)
        if args.now_iso
        else dt.datetime.now(dt.timezone.utc)
    )
    state = compute_state(now_utc)
    svg = render_svg(state)
    ET.fromstring(svg)  # Fail fast if XML is malformed

    if args.dry_run:
        print(f"DRY_RUN OK: digit={state['digit']} unit={state['unit']} badge={state['badge']} headline={state['headline']}")
        return

    SVG_PATH.parent.mkdir(parents=True, exist_ok=True)
    SVG_PATH.write_text(svg, encoding="utf-8", newline="\n")
    update_readme_badge(README_AR, state["badge"])
    update_readme_badge(README_EN, state["badge"])
    print(f"UPDATED: digit={state['digit']} unit={state['unit']} badge={state['badge']}")


if __name__ == "__main__":
    main()
