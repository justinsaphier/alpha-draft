"""Spike: can we get a short, correct company blurb for every S&P 500 stock from Wikipedia?

Research only (not app code). Compares four ways of turning a ticker into a Wikipedia article:
  1. naive   - the company name from starter-stocks.txt used as the article title
  2. search  - the MediaWiki search API, top hit for "<name> company"
  3. list    - the article linked from the ticker's row on "List of S&P 500 companies"
  4. wikidata- Wikidata items whose stock-exchange statement (P414) has ticker qualifier P249

Then it fetches intro extracts for every mapped article in batches of 20 (action=query&prop=extracts)
to measure full coverage. Polite: one request at a time, >= 6.5 s apart, generic User-Agent.

Usage:  python -I wikipedia_blurbs_spike.py <starter-stocks.txt> <output-dir>
"""
import json
import re
import sys
import time
import urllib.parse
import urllib.request

UA = "AlphaDraftResearch/1.0 (research spike; contact via project repo)"
API = "https://en.wikipedia.org/w/api.php"
REST = "https://en.wikipedia.org/api/rest_v1/page/summary/"
SPARQL = "https://query.wikidata.org/sparql"
# Wikimedia limits clients without contact info in the User-Agent to 10 requests/minute
# (https://www.mediawiki.org/wiki/Wikimedia_APIs/Rate_limits), so stay under that.
PAUSE = 6.5
_last = [0.0]
request_count = [0]


def get(url, accept="application/json", retry=True):
    wait = PAUSE - (time.time() - _last[0])
    if wait > 0:
        time.sleep(wait)
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": accept})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            body = r.read().decode("utf-8")
            status = r.status
    except urllib.error.HTTPError as e:
        body, status = e.read().decode("utf-8", "replace"), e.code
    _last[0] = time.time()
    request_count[0] += 1
    if status == 429 and retry:
        time.sleep(65)
        return get(url, accept, retry=False)
    return status, body


def api(params):
    params = {**params, "format": "json", "formatversion": "2"}
    status, body = get(API + "?" + urllib.parse.urlencode(params))
    return json.loads(body)


def load_stocks(path):
    stocks = []
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        ticker, name, sector = line.split("|")
        stocks.append({"ticker": ticker, "name": name, "sector": sector})
    return stocks


COMPANY_WORDS = re.compile(
    r"\b(company|corporation|conglomerate|multinational|manufacturer|holding|bank|insurer|insurance|"
    r"retailer|REIT|real estate investment trust|utility|provider|producer|operator|firm|developer|"
    r"maker|chain|group|business|services|airline|railroad|pharmaceutical|biotechnology|technology|"
    r"semiconductor|software|investment|asset management|brand|supplier|distributor|publisher|"
    r"broadcaster|network|exchange|trust|enterprise|carrier|refiner|miner|mining)\b",
    re.I,
)


def looks_like_company(text):
    return bool(text) and bool(COMPANY_WORDS.search(text))


# ---- 1 + 2: naive title and search, on a sample --------------------------------------------
def rest_summary(title):
    status, body = get(REST + urllib.parse.quote(title.replace(" ", "_"), safe=""))
    if status != 200:
        return {"status": status}
    j = json.loads(body)
    return {
        "status": status,
        "type": j.get("type"),
        "title": j.get("title"),
        "description": j.get("description"),
        "extract": j.get("extract"),
        "thumbnail": (j.get("thumbnail") or {}).get("source"),
    }


def search_title(name):
    j = api({"action": "query", "list": "search", "srsearch": f"{name} company", "srlimit": 1})
    hits = j.get("query", {}).get("search", [])
    return hits[0]["title"] if hits else None


# ---- 3: the S&P 500 list page -------------------------------------------------------------
def list_page_map():
    j = api({"action": "parse", "page": "List of S&P 500 companies", "prop": "wikitext"})
    text = j["parse"]["wikitext"]
    # first table = current constituents
    start = text.find("{|")
    end = text.find("|}", start)
    table = text[start:end]
    mapping = {}
    for row in table.split("\n|-"):
        # Rows use {{NyseSymbol|X}}, {{NasdaqSymbol|X}} and, for Cboe, {{BZX link|X}} (the first run
        # missed CBOE because of that last one).
        sym = re.search(r"\{\{\s*[A-Za-z ]*(?:Symbol|symbol|link)\s*\|\s*([A-Z.]+)\s*\}\}", row)
        if not sym:
            sym = re.search(r"^\s*\|\s*([A-Z]{1,5}(?:\.[A-Z])?)\s*$", row, re.M)
        link = re.search(r"\[\[([^\]|#]+)(?:#[^\]|]*)?(?:\|[^\]]*)?\]\]", row)
        if sym and link:
            mapping[sym.group(1)] = link.group(1).strip()
    return mapping


# ---- 4: Wikidata ticker property ----------------------------------------------------------
def wikidata_map(tickers):
    values = " ".join(f'"{t}"' for t in tickers)
    query = f"""
SELECT ?ticker ?item ?article ?exchangeLabel WHERE {{
  VALUES ?ticker {{ {values} }}
  ?item p:P414 ?st . ?st pq:P249 ?ticker . ?st ps:P414 ?exchange .
  VALUES ?exchange {{ wd:Q13677 wd:Q82059 }}
  OPTIONAL {{ ?article schema:about ?item ; schema:isPartOf <https://en.wikipedia.org/> }}
  SERVICE wikibase:label {{ bd:serviceParam wikibase:language "en". }}
}}"""
    status, body = get(SPARQL + "?" + urllib.parse.urlencode({"query": query, "format": "json"}),
                       accept="application/sparql-results+json")
    if status != 200:
        return {}, status
    rows = json.loads(body)["results"]["bindings"]
    out = {}
    for r in rows:
        t = r["ticker"]["value"]
        art = r.get("article", {}).get("value")
        title = urllib.parse.unquote(art.rsplit("/", 1)[1]).replace("_", " ") if art else None
        out.setdefault(t, set()).add(title)
    return {k: sorted(x for x in v if x) for k, v in out.items()}, status


# ---- batch extracts -----------------------------------------------------------------------
def batch_extracts(titles):
    out = {}
    for i in range(0, len(titles), 20):
        chunk = titles[i:i + 20]
        j = api({
            "action": "query", "prop": "extracts|pageprops|description", "exintro": 1,
            "explaintext": 1, "exsentences": 3, "exlimit": 20, "ppprop": "disambiguation",
            "redirects": 1, "titles": "|".join(chunk),
        })
        q = j.get("query", {})
        back = {}
        # Several list titles can redirect to one article (FDXF "FedEx Freight" and FDX "FedEx" both
        # land on "FedEx"), so keep every source title per resolved page.
        for r in q.get("normalized", []) + q.get("redirects", []):
            back.setdefault(r["to"], []).append(r["from"])
        def sources(title, seen=()):
            if title not in back:
                return [title]
            return [title] + [t for f in back[title] if f not in seen for t in sources(f, seen + (f,))]
        for p in q.get("pages", []):
            for src in sources(p["title"]):
                out[src] = {
                    "resolved": p["title"],
                    "missing": p.get("missing", False),
                    "disambiguation": "disambiguation" in p.get("pageprops", {}),
                    "description": p.get("description"),
                    "extract": p.get("extract", ""),
                }
    return out


SAMPLE = ["AAPL", "AMZN", "GOOGL", "GOOG", "BRK.B", "BF.B", "FOXA", "NWSA", "META", "A", "T",
          "J", "L", "D", "O", "ON", "IT", "COO", "HD", "MOS"]


def main():
    stocks = load_stocks(sys.argv[1])
    outdir = sys.argv[2]
    by_ticker = {s["ticker"]: s for s in stocks}
    report = {"sample": {}}

    lp = list_page_map()
    wd, wd_status = wikidata_map(SAMPLE)

    for t in SAMPLE:
        name = by_ticker[t]["name"]
        naive = rest_summary(name)
        found = search_title(name)
        report["sample"][t] = {
            "name": name,
            "naive": {k: naive.get(k) for k in ("status", "type", "title", "description")},
            "naive_ok": naive.get("status") == 200 and naive.get("type") == "standard"
                        and looks_like_company((naive.get("description") or "") + " " + (naive.get("extract") or "")),
            "search": found,
            "list": lp.get(t),
            "wikidata": wd.get(t),
        }

    # full coverage via the list page mapping
    missing_from_list = [s["ticker"] for s in stocks if s["ticker"] not in lp]
    titles = sorted({lp[s["ticker"]] for s in stocks if s["ticker"] in lp})
    ex = batch_extracts(titles)
    rows = []
    for s in stocks:
        title = lp.get(s["ticker"])
        e = ex.get(title, {}) if title else {}
        rows.append({
            "ticker": s["ticker"], "name": s["name"], "title": title,
            "resolved": e.get("resolved"), "description": e.get("description"),
            "extract": e.get("extract", ""), "missing": e.get("missing"),
            "disambiguation": e.get("disambiguation"),
            "company_like": looks_like_company((e.get("description") or "") + " " + (e.get("extract") or "")),
        })
    ok = [r for r in rows if r["extract"] and not r["missing"] and not r["disambiguation"]]
    lengths = sorted(len(r["extract"]) for r in ok)
    report["full"] = {
        "stocks": len(stocks),
        "list_page_rows": len(lp),
        "missing_from_list": missing_from_list,
        "with_extract": len(ok),
        "company_like": sum(1 for r in ok if r["company_like"]),
        "not_company_like": [(r["ticker"], r["resolved"], (r["description"] or "")[:60]) for r in ok if not r["company_like"]],
        "extract_chars_median": lengths[len(lengths) // 2] if lengths else 0,
        "extract_chars_max": lengths[-1] if lengths else 0,
        "wikidata_status": wd_status,
        "requests": request_count[0],
    }
    json.dump(report, open(f"{outdir}/wiki_report.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
    json.dump(rows, open(f"{outdir}/wiki_blurbs.json", "w", encoding="utf-8"), indent=1, ensure_ascii=False)
    print(json.dumps(report, indent=2, ensure_ascii=False)[:6000])


if __name__ == "__main__":
    main()
