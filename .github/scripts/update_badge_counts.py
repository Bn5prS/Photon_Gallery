import json
import os
import re
import sys
import urllib.request
from xml.sax.saxutils import escape

REPO = os.environ.get("GITHUB_REPOSITORY", "Bn5prS/Photon_Gallery")
TOKEN = os.environ.get("GITHUB_TOKEN", "").strip()


def github_get_json(url: str):
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "PhotonGallery-BadgeUpdater",
        "X-GitHub-Api-Version": "2022-11-28",
    }
    if TOKEN:
        headers["Authorization"] = f"Bearer {TOKEN}"
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=15) as resp:
        return json.loads(resp.read().decode("utf-8"))


def format_compact_count(count: int, singular: str, plural: str, plus_on_k: bool = False) -> str:
    if count >= 1000:
        tenths = count // 100
        suffix = "K+" if plus_on_k else "K"
        if tenths % 10 == 0:
            return f"{tenths // 10}{suffix} {plural}"
        return f"{tenths / 10:.1f}{suffix} {plural}"
    unit = singular if count == 1 else plural
    return f"{count} {unit}"


def fetch_stats():
    repo_data = github_get_json(f"https://api.github.com/repos/{REPO}")
    stars = int(repo_data["stargazers_count"])

    total_downloads = 0
    page = 1
    while True:
        releases = github_get_json(
            f"https://api.github.com/repos/{REPO}/releases?per_page=100&page={page}"
        )
        if not releases:
            break
        for rel in releases:
            for asset in rel.get("assets", []):
                total_downloads += int(asset.get("download_count", 0))
        if len(releases) < 100:
            break
        page += 1

    latest_release = github_get_json(f"https://api.github.com/repos/{REPO}/releases/latest")
    version_tag = str(latest_release["tag_name"]).strip()

    stars_label = format_compact_count(stars, "Star", "Stars", plus_on_k=False)
    downloads_label = format_compact_count(
        total_downloads, "Download", "Downloads", plus_on_k=True
    )
    return stars_label, downloads_label, version_tag


def update_badge(badge_id, label, icon_svg_path, dark_theme, light_theme):
    w = int(33 + len(label) * 7.4 + 14)
    h = 32
    rx = 16
    safe_label = escape(label)
    for mode, th in [("dark", dark_theme), ("light", light_theme)]:
        icon_str = icon_svg_path.format(color=th["icon"])
        svg = (
            f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">\n'
            f'  <rect width="{w}" height="{h}" rx="{rx}" fill="{th["bg"]}"/>\n'
            f'  <svg x="11" y="8" width="16" height="16" viewBox="0 0 24 24">\n'
            f"    {icon_str}\n"
            f"  </svg>\n"
            f'  <text x="33" y="20" font-family="system-ui, -apple-system, \'Segoe UI\', Roboto, sans-serif" '
            f'font-size="12" font-weight="600" fill="{th["text"]}">{safe_label}</text>\n'
            f"</svg>\n"
        )
        path = f"assets/readme/{mode}/{badge_id}.svg"
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(svg)


def sync_readme_alts(alt_map):
    readme_path = "README.md"
    if not os.path.exists(readme_path):
        return
    with open(readme_path, "r", encoding="utf-8") as f:
        content = f.read()
    updated = content
    for badge_id, label in alt_map.items():
        pattern = rf'(<img src="assets/readme/light/{re.escape(badge_id)}\.svg" alt=")[^"]*(")'
        updated = re.sub(pattern, rf"\g<1>{label}\g<2>", updated)
    if updated != content:
        with open(readme_path, "w", encoding="utf-8", newline="\n") as f:
            f.write(updated)


def main():
    stars_label, downloads_label, version_label = fetch_stats()
    print(f"Stats: {stars_label} | {downloads_label} | {version_label}")

    star_icon = '<path d="M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z" fill="none" stroke="{color}" stroke-width="1.8" stroke-linejoin="round"/>'
    dl_icon = '<path d="M12 4v11m0 0l-4.5-4.5M12 15l4.5-4.5M5 19h14" fill="none" stroke="{color}" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/>'
    tag_icon = '<path d="M20.59 13.41l-7.17 7.17a2 2 0 0 1-2.83 0L2 12V2h10l8.59 8.59a2 2 0 0 1 0 2.82zM7 7h.01" fill="none" stroke="{color}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/>'

    update_badge(
        "badge-stars",
        stars_label,
        star_icon,
        {"bg": "#EDE0BF", "icon": "#6B5116", "text": "#3B2B07"},
        {"bg": "#FAF0D7", "icon": "#785B18", "text": "#3D2D08"},
    )
    update_badge(
        "badge-downloads",
        downloads_label,
        dl_icon,
        {"bg": "#CBEADF", "icon": "#185C45", "text": "#0B3B2B"},
        {"bg": "#E0F3EB", "icon": "#186048", "text": "#0B3B2B"},
    )
    update_badge(
        "badge-version",
        version_label,
        tag_icon,
        {"bg": "#D0E3FA", "icon": "#1E4E7F", "text": "#103154"},
        {"bg": "#E1EEFC", "icon": "#1F5387", "text": "#103154"},
    )

    sync_readme_alts(
        {
            "badge-stars": stars_label,
            "badge-downloads": downloads_label,
            "badge-version": version_label,
        }
    )
    print("Updated README stat badges successfully.")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"Failed to update badges: {exc}", file=sys.stderr)
        sys.exit(1)
