# Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
"""Looks for new holes in DSM and its packages and opens an issue with a draft for assets/threats.json. It changes no files: a person reads the draft first.

Sources: the feed of Synology's advisories, the CVE list (versions, how grave, whether a password is needed), the catalogue of CISA (what is used in attacks).
DRY=1: only print. FROM=dir: read feed.xml, kev.json, CVE-*.json and issues.json from there instead of the network, for the test."""
import json, os, re, sys, html, urllib.request, urllib.error, email.utils, datetime, xml.etree.ElementTree as ET

FEED = "https://www.synology.com/api/rssfeed/security/en-us"
CVES = "https://raw.githubusercontent.com/CVEProject/cvelistV5/main/cves/"
KEV = "https://raw.githubusercontent.com/cisagov/kev-data/main/known_exploited_vulnerabilities.json"
DRY, FROM = os.environ.get("DRY") == "1", os.environ.get("FROM", "")
REPO, TOKEN = os.environ.get("GITHUB_REPOSITORY", ""), os.environ.get("GITHUB_TOKEN", "")
MINE = re.compile(r"synology|^plex", re.I)  # whose holes of the catalogue concern us
DAYS, MOST = 45, 5  # how far back an advisory may lie, and how many issues one run may open


def get(url, name, most=20 << 20):
    if FROM:
        try: return open(os.path.join(FROM, name), "rb").read()
        except OSError: return None
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "polka-threats"}), timeout=60) as r: b = r.read(most + 1)
    except urllib.error.HTTPError as e:
        if e.code == 404: return None
        raise
    if len(b) > most: raise ValueError("too long: " + url)
    return b


def plain(s, n=200):
    """Foreign words go into an issue as plain words: no links, no mentions, no markup."""
    return re.sub(r"\s+", " ", re.sub(r"[^\w\s.,:()/+-]", " ", html.unescape(re.sub(r"<[^>]*>", " ", str(s))))).replace("//", " ").replace("www.", "www ").strip()[:n]


def cve(c):
    y, n = c[4:].split("-"); b = get(CVES + f"{y}/{n[:-3] or '0'}xxx/{c}.json", c + ".json", 2 << 20)
    if not b: return {"id": c}
    try:
        d = json.loads(b)["containers"]; a = d["cna"]; m = [x[k] for x in a.get("metrics", []) for k in x if k.startswith("cvssV")]
        v = next((x for x in m if x.get("vectorString")), {}); vec = v.get("vectorString", "")
        vers = [(plain(p.get("product", ""), 60), [plain(x, 20) for x in p.get("platforms", [])], plain(q.get("version", ""), 30), plain(q["lessThan"], 40)) for p in a.get("affected", []) for q in p.get("versions", []) if q.get("status") == "affected" and q.get("lessThan")]
        return {"id": c, "score": v.get("baseScore"), "say": plain(v.get("baseSeverity", ""), 12), "free": "/AV:N/" in vec and "/PR:N/" in vec + "/" and "/UI:N/" in vec + "/", "vers": vers[:40]}
    except (ValueError, KeyError, TypeError, AttributeError): return {"id": c}


def draft(sa, name, cs, hit):
    """The form of assets/threats.json. Red only for what is used already or opens from the network without a password; the words are left to a person."""
    x = {"id": "sa" + re.sub(r"\D", "", sa)[:4], "lv": "bad" if hit or any(c.get("free") and (c.get("score") or 0) >= 9 for c in cs) else "soso", "hit": hit, "ru": [name, "ОПИСАТЬ"], "en": [name, "DESCRIBE"], "src": "Synology-" + sa}
    dsm, packs = {}, {}
    for c in cs:
        for prod, plat, ver, to in c.get("vers", []):
            m = re.match(r"(\d+\.\d+(?:\.\d+)?)-(\d+)(?:-(\d+))?$", to)
            if "DiskStation Manager" in prod and m:
                r = [m[1] if m[1].count(".") == 2 else m[1] + ".0", int(m[2]), int(m[3] or 0)]
                if r[1:] > dsm.get(r[0], r)[1:] or r[0] not in dsm: dsm[r[0]] = r
            elif prod and "Manager (DSM)" not in prod and "BeeStation" not in prod and re.match(r"\d", to):
                low = min((re.findall(r"\d+\.\d+", p)[0] for p in plat if re.search(r"\d+\.\d+", p)), key=lambda s: [int(i) for i in s.split(".")], default="7.0"); p = packs.setdefault(prod, {})
                num = lambda s: [int(i) for i in re.findall(r"\d+", s)]
                if low not in p or num(to) > num(p[low]): p[low] = to
    if dsm: x["dsm"] = sorted(dsm.values(), key=lambda r: [int(i) for i in r[0].split(".")], reverse=True)
    if packs: x["packs"] = [{"id": k, "fix": v} for k, v in packs.items()]
    return x


def opened():
    """Everything that has an issue already, open or closed: closed means "seen, not needed"."""
    if FROM: return json.loads(get("", "issues.json") or b"[]")
    if not REPO: return []
    out, page = [], 1
    while page < 11:
        r = urllib.request.Request(f"https://api.github.com/repos/{REPO}/issues?state=all&per_page=100&page={page}", headers={"User-Agent": "polka-threats", "Accept": "application/vnd.github+json", **({"Authorization": "Bearer " + TOKEN} if TOKEN else {})})
        with urllib.request.urlopen(r, timeout=60) as a: l = json.load(a)
        out += [x["title"] for x in l]; page += 1
        if len(l) < 100: break
    return out


def issue(title, body):
    print("== " + title + "\n" + body + "\n")
    if DRY or FROM: return
    r = urllib.request.Request(f"https://api.github.com/repos/{REPO}/issues", json.dumps({"title": title, "body": body}).encode(), {"User-Agent": "polka-threats", "Accept": "application/vnd.github+json", "Authorization": "Bearer " + TOKEN})
    with urllib.request.urlopen(r, timeout=60) as a: a.read()


def main():
    own = open("assets/threats.json", encoding="utf-8").read(); known = {x["src"].replace("Synology-", ""): x for x in json.loads(own)["list"]}
    kev = {v["cveID"]: v for v in json.loads(get(KEV, "kev.json"))["vulnerabilities"]}; feed = ET.fromstring(get(FEED, "feed.xml")); items = feed.findall(".//item")
    if not items or not kev: sys.exit("a source came empty: its form may have changed")
    now = datetime.datetime.now(datetime.timezone.utc); have, n, told = opened(), 0, set()
    for it in items:
        t = plain(it.findtext("title", ""), 120); m = re.search(r"SA-\d\d:\d\d+", t)
        if not m: continue
        sa = m[0]; text = it.findtext("description", ""); ids = sorted(set(re.findall(r"CVE-20\d\d-\d{4,7}", text)))[:40]; used = [i for i in ids if i in kev]; told.update(used)
        try: at = email.utils.parsedate_to_datetime(it.findtext("pubDate", "")); age = (now - (at if at.tzinfo else at.replace(tzinfo=datetime.timezone.utc))).days
        except (TypeError, ValueError): age = 0
        late = sa in known and used and not known[sa].get("hit"); title = f"Threat in use: {sa}" if late else f"New advisory: {t}"
        if not late and (sa in known or age > DAYS) or any(("in use: " + sa if late else sa) in h for h in have): continue
        if n >= MOST: print("more is left for the next run"); break
        cs = [cve(i) for i in ids]; name = re.sub(r".*SA-\d\d:\d\d+\s*", "", t) or "DSM"
        rows = "\n".join("| {} | {} {} | {} | {} |".format(c["id"], c.get("score") or "?", c.get("say", ""), "no" if c.get("free") else "yes" if c.get("score") else "?", "yes, since " + plain(kev[c["id"]]["dateAdded"], 10) if c["id"] in kev else "not known") for c in cs)
        issue(title, f"https://www.synology.com/security/advisory/{'Synology_SA_' + sa[3:].replace(':', '_')}\n\n{plain(text, 400)}\n\n" + ("| CVE | Score | Password needed | Used in attacks |\n|---|---|---|---|\n" + rows + "\n\n" if cs else "No CVE is named: take the versions from the advisory.\n\n") + "Draft for `assets/threats.json`. Check the versions and the ids of the packages, write the words in both languages, set a new `date`.\n\n```json\n" + json.dumps(draft(sa, name, cs, bool(used)), ensure_ascii=False, indent=1) + "\n```\n\nNot needed in the list? Close this issue, it will not come back."); n += 1
    for i, v in kev.items():  # used in attacks, but in no advisory of the feed
        who = plain(v.get("vendorProject", ""), 40)
        if not MINE.search(who) or i in told or i in own or any(i in h for h in have) or (now.date() - datetime.date.fromisoformat(v["dateAdded"])).days > DAYS: continue
        if n >= MOST: break
        issue(f"Threat in use: {i}, {plain(v.get('product', ''), 60)}", f"{plain(v.get('shortDescription', ''), 400)}\n\nAdded to the CISA catalogue on {plain(v['dateAdded'], 10)}. No Synology advisory names it yet.\n\nhttps://www.cve.org/CVERecord?id={i}"); n += 1
    print("issues:", n)


main()
