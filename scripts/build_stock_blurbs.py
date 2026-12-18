"""Builds skeleton/src/main/resources/stock-blurbs.json: what each S&P 500 company does, in a line or two.

Run it by hand once a quarter, or when the stock list changes, and commit the result. The app only
reads the JSON file; neither the app nor its tests ever call Wikipedia.

    python -I scripts/build_stock_blurbs.py [--raw-dir DIR]

How it works (about 30 requests, which takes 3 to 4 minutes):
  1. "List of S&P 500 companies" on Wikipedia maps each ticker to its article, and gives the
     sub-industry, headquarters and founding year. Titles are never guessed from company names:
     that was wrong for almost half of the tricky ones ("Amazon" is a river).
  2. The article intros and Wikidata's one-line descriptions are fetched 20 articles at a time.
  3. A ticker whose link leads nowhere falls back to Wikipedia's search, and the hit is only used
     when it reads like a company with a matching name.

Wikimedia allows 10 requests a minute from clients that give no contact details, so requests are 6.5
seconds apart. Keep the User-Agent generic: no names, email addresses or account names.

With --raw-dir every answer is saved, and a later run with the same folder reuses the saved answers,
so the parsing can be changed without asking Wikipedia again.

Licences: the blurb is the start of the Wikipedia article (CC BY-SA 4.0, so the app links to it), the
tagline is Wikidata's description (CC0), and the other fields are facts.
"""
import argparse
import datetime
import hashlib
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
RESOURCES = ROOT / "skeleton" / "src" / "main" / "resources"
USER_AGENT = "AlphaDraftBlurbBuilder/1.0"
API = "https://en.wikipedia.org/w/api.php"
PAUSE_SECONDS = 6.5
BATCH = 20
MAX_BLURB = 340

COMPANY_WORDS = re.compile(
    r"\b(company|corporation|conglomerate|multinational|manufacturer|bank|insurer|insurance|retailer|"
    r"real estate investment trust|utility|provider|producer|operator|firm|developer|maker|chain|"
    r"subsidiary|business|airline|railroad|supplier|distributor|publisher)\b", re.I)


class Wikipedia:
    def __init__(self, raw_dir):
        self.raw_dir = raw_dir
        self.last = 0.0
        self.requests = 0

    def get(self, params):
        query = urllib.parse.urlencode({**params, "format": "json", "formatversion": "2"})
        saved = self.raw_dir and self.raw_dir / (hashlib.sha256(query.encode()).hexdigest()[:20] + ".json")
        if saved and saved.exists():
            return json.loads(saved.read_text(encoding="utf-8"))
        body = self._fetch(f"{API}?{query}")
        answer = json.loads(body)
        if "error" in answer:
            raise RuntimeError(f"Wikipedia answered: {answer['error'].get('info')}")
        if saved:
            saved.write_text(body, encoding="utf-8")
        return answer

    def _fetch(self, url, retry=True):
        wait = PAUSE_SECONDS - (time.monotonic() - self.last)
        if self.requests and wait > 0:
            time.sleep(wait)
        self.requests += 1
        request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                return response.read().decode("utf-8")
        except urllib.error.HTTPError as error:
            if error.code == 429 and retry:
                print("  Told to slow down; waiting a minute", file=sys.stderr)
                time.sleep(65)
                return self._fetch(url, retry=False)
            raise
        finally:
            self.last = time.monotonic()


def load_stocks(path):
    stocks = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#"):
            ticker, name, _sector = line.split("|")
            stocks.append((ticker, name))
    return stocks


def plain(cell):
    """Wikitext of one table cell as plain text."""
    cell = re.sub(r"<ref[^>]*/>|<ref.*?</ref>", "", cell, flags=re.S)
    cell = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", cell)
    cell = re.sub(r"\{\{[^{}]*\}\}|<[^>]+>|'''?", "", cell)
    return re.sub(r"\s+", " ", cell).strip(" |")


def parse_constituents(wikitext):
    """{ticker: {title, industry, headquarters, founded}} from the page's first table."""
    start = wikitext.find("{|")
    table = wikitext[start:wikitext.find("\n|}", start)]
    companies = {}
    for row in table.split("\n|-")[1:]:
        # {{NyseSymbol|MMM}}, {{NasdaqSymbol|AAPL}} and, for Cboe, {{BZX link|CBOE}}.
        symbol = re.search(r"\{\{[^{}|]*(?:symbol|link)[^{}|]*\|\s*([A-Z]+(?:\.[A-Z])?)\s*[|}]", row, re.I)
        if not symbol:
            continue
        # Cells are separated by "||" or start on their own line. Pipes inside links are not separators.
        cells = [c for c in re.split(r"\|\||\n\|", row) if c.strip()]
        at = next(i for i, cell in enumerate(cells) if symbol.group(0)[:-1] in cell)
        cells = cells[at + 1:]
        link = re.search(r"\[\[([^\]|#]+)", cells[0]) if cells else None
        text = [plain(cell) for cell in cells]
        founded = re.search(r"\b(1[6-9]\d\d|20\d\d)\b", text[-1]) if len(text) >= 5 else None
        companies[symbol.group(1)] = {
            "title": link.group(1).strip().replace("_", " ") if link else None,
            "industry": text[2] if len(text) > 2 and text[2] else None,
            "headquarters": text[3] if len(text) > 3 and text[3] else None,
            "founded": int(founded.group(1)) if founded else None,
        }
    return companies


def fetch_articles(wiki, titles):
    """{asked title: page}. Several titles may lead to one article, as FDX and FDXF did to FedEx."""
    out = {}
    for i in range(0, len(titles), BATCH):
        chunk = titles[i:i + BATCH]
        print(f"  Articles {i + 1} to {i + len(chunk)} of {len(titles)}", file=sys.stderr)
        query = wiki.get({
            "action": "query", "prop": "extracts|pageprops|description", "exintro": 1, "explaintext": 1,
            "exlimit": BATCH, "ppprop": "disambiguation", "descprefersource": "central", "redirects": 1,
            "titles": "|".join(chunk)})["query"]
        moved = {r["from"]: r["to"] for r in query.get("normalized", []) + query.get("redirects", [])}
        pages = {page["title"]: page for page in query.get("pages", [])}
        for title in chunk:
            found, hops = title, 0
            while found in moved and hops < 5:
                found, hops = moved[found], hops + 1
            out[title] = pages.get(found)
    return out


def usable(page):
    return bool(page and page.get("extract") and "disambiguation" not in page.get("pageprops", {}))


def same_company(name, title):
    """The first real word of the name must be in the title: a search hit is not proof."""
    words = [w for w in re.findall(r"[a-z0-9]+", name.lower()) if w not in ("the", "inc", "company")]
    return bool(words) and words[0] in re.findall(r"[a-z0-9]+", title.lower())


ABBREVIATIONS = re.compile(r"(?:\b(?:Inc|Co|Cos|Corp|Ltd|LLC|Bros|Jr|Sr|Dr|Mr|Mrs|Ms|St|No|vs|etc|est|Mt|Ft|Sept?|"
                           r"Jan|Feb|Aug|Oct|Nov|Dec|approx|dba|d\.b\.a|L\.P|S\.A|N\.V|P\.L\.C)|\b[A-Z](?:\.[A-Z])*)$")


def sentences(text):
    out, start = [], 0
    for end in re.finditer(r"[.!?](?:[\"”)])?\s+(?=[\"“(]?[A-Z0-9])", text):
        if text[end.start()] == "." and ABBREVIATIONS.search(text[start:end.start()]):
            continue
        out.append(text[start:end.end()].strip())
        start = end.end()
    out.append(text[start:].strip())
    return [s for s in out if s]


def without_pronunciations(text):
    """"eBay Inc. ( EE-bay, styled as ebay)" -> "eBay Inc. (styled as ebay)". Cards have no room for them."""
    def tidy(match):
        inside = match.group(1)
        # The plain-text extract drops the phonetic template but keeps the space after the bracket.
        if inside.startswith(" "):
            inside = re.sub(r"^[^,;]*[,;]?", "", inside)
        inside = re.sub(r"(?:[A-Z][a-z]+: )?\[[^\]]*\]|/[^/\s]*[ˈæɪʊəɛ][^/]*/(?: [A-Za-zə]+(?:-[A-Za-zə]+)+)?", "", inside)
        inside = inside.strip(" ,;:")
        return f"({inside})" if inside not in ("", "English") else ""
    return re.sub(r"\(([^()]*)\)", tidy, text)


def blurb_from(extract):
    """The first two sentences, or one when two would be too long for a card."""
    text = without_pronunciations(re.sub(r"[ \t\xa0]*\n\s*|\xa0", " ", extract))
    text = re.sub(r"\s{2,}", " ", text)
    text = re.sub(r" +([,;:)]|\.(?=\s|$))", r"\1", text).strip()
    parts = sentences(text)
    if not parts:
        return None
    blurb = parts[0]
    if len(parts) > 1 and len(blurb) + 1 + len(parts[1]) <= MAX_BLURB:
        blurb = f"{blurb} {parts[1]}"
    if len(blurb) > MAX_BLURB:
        blurb = blurb[:MAX_BLURB].rsplit(" ", 1)[0].rstrip(" ,;:") + "…"
    return blurb


def search(wiki, name):
    core = re.sub(r",? (?:Inc\.?|Corporation|Company|plc)$|\(.*\)", "", name).strip()
    hits = wiki.get({"action": "query", "list": "search", "srsearch": core, "srlimit": 5})
    return [hit["title"] for hit in hits["query"]["search"] if same_company(name, hit["title"])]


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--raw-dir", type=pathlib.Path, help="save every answer here and reuse saved ones")
    parser.add_argument("--out", type=pathlib.Path, default=RESOURCES / "stock-blurbs.json")
    args = parser.parse_args()
    if args.raw_dir:
        args.raw_dir.mkdir(parents=True, exist_ok=True)

    stocks = load_stocks(RESOURCES / "starter-stocks.txt")
    wiki = Wikipedia(args.raw_dir)
    page = wiki.get({"action": "parse", "page": "List of S&P 500 companies", "prop": "wikitext"})
    listed = parse_constituents(page["parse"]["wikitext"])
    if len(listed) < 400:
        sys.exit(f"Only {len(listed)} companies found on the list page; its layout has probably changed.")

    titles = sorted({listed[t]["title"] for t, _ in stocks if t in listed and listed[t]["title"]})
    articles = fetch_articles(wiki, titles)

    # Only for stocks on the current list: one that has left the index gets no guess, and shows no blurb.
    found_by_search = {}
    for ticker, name in stocks:
        if ticker in listed and not usable(articles.get(listed[ticker]["title"])):
            found_by_search[ticker] = search(wiki, name)
    if any(found_by_search.values()):
        hits = sorted({title for titles in found_by_search.values() for title in titles})
        articles.update(fetch_articles(wiki, hits))

    # An article another company is listed under describes that company, not this one: FedEx Freight's
    # link leads to FedEx. (GOOG and GOOGL have the same link, so they keep their shared article.)
    direct = {facts["title"] for facts in listed.values() if facts["title"]}

    out, missing = {}, []
    for ticker, _name in stocks:
        facts = listed.get(ticker)
        article = articles.get(facts["title"]) if facts else None
        if article and article["title"] != facts["title"] and article["title"] in direct:
            article = None
        if not usable(article):
            article = next((articles[t] for t in found_by_search.get(ticker, []) if usable(articles.get(t))
                            and COMPANY_WORDS.search(articles[t]["extract"][:400])), None)
        entry = {}
        if article:
            entry = {"article": article["title"], "tagline": article.get("description"),
                     "blurb": blurb_from(article["extract"])}
        else:
            missing.append(ticker)
        for key in ("industry", "headquarters", "founded"):
            if facts:
                entry[key] = facts[key]
        entry = {key: value for key, value in entry.items() if value}
        if entry:
            out[ticker] = entry

    args.out.write_text(json.dumps({
        "source": "Wikipedia (blurbs, CC BY-SA 4.0) and Wikidata (taglines, CC0)",
        "fetched": datetime.date.today().isoformat(),
        "stocks": out}, indent=1, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
    print(f"{len(out)} stocks written, {wiki.requests} requests. No article for: {', '.join(missing) or 'none'}")


if __name__ == "__main__":
    main()
