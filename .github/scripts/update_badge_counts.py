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
    w = int(38 + len(label) * 7.4 + 14)
    h = 36
    rx = 18
    safe_label = escape(label)
    for mode, th in [("dark", dark_theme), ("light", light_theme)]:
        icon_str = icon_svg_path.format(color=th["icon"])
        svg = (
            f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">\n'
            f'  <rect width="{w}" height="{h}" rx="{rx}" fill="{th["bg"]}" stroke="{th["border"]}" stroke-width="1.2"/>\n'
            f'  <svg x="12" y="9" width="18" height="18" viewBox="0 0 24 24">\n'
            f"    {icon_str}\n"
            f"  </svg>\n"
            f'  <text x="38" y="22.5" font-family="system-ui, -apple-system, \'Segoe UI\', Roboto, sans-serif" '
            f'font-size="12.5" font-weight="600" fill="{th["text"]}">{safe_label}</text>\n'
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

    star_icon = '<path d="M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z" fill="{color}"/>'
    dl_icon = '<path d="M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM17 13l-5 5-5-5h3V9h4v4h3z" fill="{color}"/>'
    tag_icon = '<path d="M21.41 11.58l-9-9C12.05 2.22 11.55 2 11 2H4c-1.1 0-2 .9-2 2v7c0 .55.22 1.05.59 1.42l9 9c.36.36.86.58 1.41.58s1.05-.22 1.41-.59l7-7c.37-.36.59-.86.59-1.41s-.23-1.06-.59-1.42zM5.5 7C4.67 7 4 6.33 4 5.5S4.67 4 5.5 4 7 4.67 7 5.5 6.33 7 5.5 7z" fill="{color}"/>'

    update_badge(
        "badge-stars",
        stars_label,
        star_icon,
        {"bg": "#251E14", "border": "#3B3120", "icon": "#FFB951", "text": "#F5E0C2"},
        {"bg": "#FFF8F0", "border": "#F0DEC8", "icon": "#785900", "text": "#281A00"},
    )
    update_badge(
        "badge-downloads",
        downloads_label,
        dl_icon,
        {"bg": "#14221B", "border": "#20382D", "icon": "#8BF8CA", "text": "#CBEBDD"},
        {"bg": "#F0FAF5", "border": "#C6E7D7", "icon": "#006C4C", "text": "#002114"},
    )
    update_badge(
        "badge-version",
        version_label,
        tag_icon,
        {"bg": "#142024", "border": "#1F353C", "icon": "#80D5E4", "text": "#C4E8EE"},
        {"bg": "#F0F9FB", "border": "#C3E5EC", "icon": "#006874", "text": "#001F24"},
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
