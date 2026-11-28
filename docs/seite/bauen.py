# -*- coding: utf-8 -*-
"""Baut die Fischteich-Anleitung als eine einzige HTML-Seite im Purple-Docs-Aufbau mit Purple UI.

Purple UI und Purple Docs sind private Projekte und liegen NICHT in diesem Repo. Das Skript liest sie vom PC:
    python docs/seite/bauen.py <Purple-UI-Ordner> <Purple-Docs-Ordner>
      Purple-UI-Ordner:   Paket-Wurzel von @forky/purple-ui (enthaelt src/theme, src/components ...)
      Purple-Docs-Ordner: Checkout von purple-docs (enthaelt src/styles/docs.css)
Ergebnis: build/Fischteich-Anleitung.html (alles eingebettet, eine Datei, z. B. als claude.ai-Artefakt teilbar)

Den Inhalt aendert man in docs/seite/inhalt.html (eine <section data-page> pro Seite).
"""
import html
import os
import re
import sys

HIER = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HIER))
OUT = os.path.join(ROOT, "build", "Fischteich-Anleitung.html")


def lesen(pfad):
    with open(pfad, encoding="utf-8") as f:
        return f.read()


def ohne_imports(css):
    return re.sub(r'^@import[^;]*;\s*$', "", css, flags=re.M)


def block(css, selektor):
    """Den Inhalt des ersten Blocks mit genau diesem Selektor holen (Klammern zaehlen)."""
    start = css.index(selektor + " {")
    i = css.index("{", start) + 1
    tiefe = 1
    j = i
    while tiefe:
        if css[j] == "{":
            tiefe += 1
        elif css[j] == "}":
            tiefe -= 1
        j += 1
    return css[i:j - 1]


def css_buendeln(pui, docs):
    s = os.path.join(pui, "src")
    tokens = lesen(os.path.join(s, "theme", "tokens.css"))
    teile = [
        tokens,
        lesen(os.path.join(s, "theme", "base.css")),
        lesen(os.path.join(s, "system", "platform-flow.css")),
        ohne_imports(lesen(os.path.join(s, "system", "index.css"))),
        lesen(os.path.join(s, "layout", "index.css")),
        lesen(os.path.join(s, "components", "quick-selection.css")),
        ohne_imports(lesen(os.path.join(s, "components", "index.css"))),
        lesen(os.path.join(docs, "src", "styles", "docs.css")),
    ]
    # Ohne JavaScript: helles Theme ueber prefers-color-scheme / data-theme des Artefakt-Betrachters
    hell = block(tokens, '[data-p-mode="light"]')
    teile.append("@media (prefers-color-scheme: light) { :root:not([data-p-mode]):not([data-theme=\"dark\"]) {" + hell + "} }")
    teile.append(':root[data-theme="light"]:not([data-p-mode]) {' + hell + "}")
    teile.append(lesen(os.path.join(HIER, "seite.css")))
    css = "\n".join(teile)
    css = re.sub(r"/\*.*?\*/", "", css, flags=re.S)
    css = re.sub(r"\n\s*\n+", "\n", css)
    return css


def seiten(inhalt):
    muster = re.compile(r'<section data-page="([^"]+)" data-gruppe="([^"]+)" data-titel="([^"]+)">(.*?)</section>', re.S)
    return [(m.group(1), html.unescape(m.group(2)), html.unescape(m.group(3)), m.group(4)) for m in muster.finditer(inhalt)]


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    pui, docs = sys.argv[1], sys.argv[2]
    css = css_buendeln(pui, docs)
    liste = seiten(lesen(os.path.join(HIER, "inhalt.html")))
    if not liste:
        raise SystemExit("Keine Seiten in inhalt.html gefunden")

    # Seitenleiste: Gruppen wie bei Purple Docs (p-tree mit details/summary)
    gruppen = []
    for pid, gruppe, titel, _ in liste:
        if not gruppen or gruppen[-1][0] != gruppe:
            gruppen.append((gruppe, []))
        gruppen[-1][1].append((pid, titel))

    def nav(prefix):
        z = [f'<nav class="p-tree docs-nav" aria-label="Dokumentnavigation" id="{prefix}-navigation"><ul class="docs-nav-list" data-depth="0">']
        for gruppe, eintraege in gruppen:
            z.append(f'<li class="docs-nav-group"><details open><summary>{html.escape(gruppe)}</summary><ul class="docs-nav-list" data-depth="1">')
            for pid, titel in eintraege:
                z.append(f'<li><a class="docs-nav-link" href="#{pid}" data-nav="{pid}"><span>{html.escape(titel)}</span></a></li>')
            z.append("</ul></details></li>")
        z.append("</ul></nav>")
        return "".join(z)

    def tabellen_stapeln(koerper):
        """Purple-UI-Tabellen am Handy stapeln: jede Zelle bekommt ihre Spaltenueberschrift als data-label."""
        def eine(m):
            t = m.group(0)
            koepfe = [re.sub(r"<[^>]+>", "", k) for k in re.findall(r"<th[^>]*>(.*?)</th>", t, re.S)]
            def zeile(z):
                zellen = iter(koepfe)
                return re.sub(r"<td>", lambda _: f'<td data-label="{html.escape(next(zellen, ""))}">', z.group(0))
            t = re.sub(r"<tr>.*?</tr>", zeile, t, flags=re.S)
            t = t.replace('<table class="p-table">', '<table class="p-table p-data-table">', 1)
            return t.replace('<div class="p-table-wrap docs-table-wrap">', '<div class="p-table-wrap docs-table-wrap" data-p-mobile="stack">', 1)
        return re.sub(r'<div class="p-table-wrap docs-table-wrap">.*?</table></div>', eine, koerper, flags=re.S)

    artikel = []
    for n, (pid, gruppe, titel, koerper) in enumerate(liste):
        koerper = tabellen_stapeln(koerper)
        versteckt = "" if n == 0 else " hidden"
        artikel.append(f'<div class="docs-page" data-page="{pid}" data-gruppe="{html.escape(gruppe)}" '
                       f'data-titel="{html.escape(titel)}"{versteckt}><div class="docs-prose p-prose">{koerper.strip()}</div></div>')

    vorlage = lesen(os.path.join(HIER, "vorlage.html"))
    seite = (vorlage.replace("/*CSS*/", css)
             .replace("<!--NAV_DESKTOP-->", nav("desktop"))
             .replace("<!--NAV_MOBIL-->", nav("mobile"))
             .replace("<!--SEITEN-->", "\n".join(artikel))
             .replace("/*JS*/", lesen(os.path.join(HIER, "seite.js"))))
    # Server-Icon (64x64) aus server/server-icon.png als data-URI einbetten
    import base64
    with open(os.path.join(ROOT, "server", "server-icon.png"), "rb") as f:
        icon = "data:image/png;base64," + base64.b64encode(f.read()).decode()
    seite = seite.replace("{{SERVER_ICON}}", icon)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write(seite)
    print(f"fertig: {OUT} ({len(liste)} Seiten, {len(seite) // 1024} KB)")


if __name__ == "__main__":
    main()
