(function () {
  "use strict";
  var root = document.documentElement;
  var seiten = Array.prototype.slice.call(document.querySelectorAll(".docs-page"));
  var ids = seiten.map(function (s) { return s.dataset.page; });
  var toc = document.querySelector("[data-toc]");
  var pag = document.querySelector("[data-pagination]");
  var drawer = document.getElementById("docs-navigation");
  var suche = document.getElementById("docs-search");
  var eingabe = document.querySelector("[data-search-input]");
  var treffer = document.querySelector("[data-search-results]");
  var status = document.querySelector("[data-search-status]");
  var aktuell = null;

  function esc(t) { var d = document.createElement("div"); d.textContent = t; return d.innerHTML; }

  // Ueberschriften-IDs eindeutig pro Seite machen (Seite~Abschnitt), damit #links eindeutig sind
  seiten.forEach(function (s) {
    s.querySelectorAll("h2[id], h3[id]").forEach(function (h) { h.dataset.anker = h.id; h.id = s.dataset.page + "-" + h.id; });
  });

  function zeigen(id, anker) {
    if (ids.indexOf(id) < 0) id = ids[0];
    var i = ids.indexOf(id);
    seiten.forEach(function (s) { s.hidden = s.dataset.page !== id; });
    var s = seiten[i];
    aktuell = id;
    document.querySelectorAll("[data-nav]").forEach(function (a) {
      if (a.dataset.nav === id) a.setAttribute("aria-current", "page"); else a.removeAttribute("aria-current");
    });
    document.querySelector("[data-crumb-gruppe]").textContent = s.dataset.gruppe;
    document.querySelector("[data-crumb-titel]").textContent = s.dataset.titel;
    document.querySelector("[data-meta-gruppe]").textContent = "#" + s.dataset.gruppe.toLowerCase().replace(/\s+/g, "-");
    var hs = s.querySelectorAll("h2[id], h3[id]");
    toc.innerHTML = hs.length ? "" : '<li class="docs-toc-empty">Keine Unterabschnitte</li>';
    hs.forEach(function (h) {
      var li = document.createElement("li");
      li.dataset.level = h.tagName === "H3" ? "3" : "2";
      li.innerHTML = '<a href="#' + h.id + '">' + esc(h.textContent) + "</a>";
      toc.appendChild(li);
    });
    var vor = seiten[i - 1], nach = seiten[i + 1];
    pag.innerHTML = (vor ? '<a class="p-card docs-page-link" href="#' + vor.dataset.page + '" rel="prev"><small>Zurück</small><strong>' + esc(vor.dataset.titel) + "</strong></a>" : "<span></span>")
      + (nach ? '<a class="p-card docs-page-link docs-page-link--next" href="#' + nach.dataset.page + '" rel="next"><small>Weiter</small><strong>' + esc(nach.dataset.titel) + "</strong></a>" : "");
    if (anker) {
      var ziel = document.getElementById(anker);
      if (ziel) { ziel.scrollIntoView(); return; }
    }
    window.scrollTo(0, 0);
  }

  function route() {
    var h = decodeURIComponent((location.hash || "").slice(1));
    if (!h) return zeigen(ids[0]);
    if (ids.indexOf(h) >= 0) return zeigen(h);
    var teil = h.split("-")[0];
    // Abschnitt einer Seite: "seite-abschnitt" (Seiten-IDs koennen selbst Bindestriche haben)
    for (var k = 0; k < ids.length; k++) {
      if (h.indexOf(ids[k] + "-") === 0) return zeigen(ids[k], h);
    }
    zeigen(ids.indexOf(teil) >= 0 ? teil : ids[0]);
  }
  window.addEventListener("hashchange", route);
  route();

  // Hell / Dunkel
  var knopf = document.querySelector("[data-theme-toggle]");
  function modusText() { knopf.setAttribute("aria-label", root.dataset.pMode === "dark" ? "Zum hellen Theme wechseln" : "Zum dunklen Theme wechseln"); }
  modusText();
  knopf.addEventListener("click", function () {
    root.dataset.pMode = root.dataset.pMode === "dark" ? "light" : "dark";
    try { localStorage.setItem("fischteich-modus", root.dataset.pMode); } catch (e) {}
    modusText();
  });
  // Theme des Artefakt-Betrachters folgen, solange niemand selbst umgeschaltet hat
  new MutationObserver(function () {
    var gespeichert = null;
    try { gespeichert = localStorage.getItem("fischteich-modus"); } catch (e) {}
    var t = root.getAttribute("data-theme");
    if (!gespeichert && (t === "light" || t === "dark") && root.dataset.pMode !== t) { root.dataset.pMode = t; modusText(); }
  }).observe(root, { attributes: true, attributeFilter: ["data-theme"] });

  // Navigation am Handy
  function oeffnen(d) { if (d && !d.open) { try { d.showModal(); } catch (e) { d.setAttribute("open", ""); } } }
  function schliessen(d) { if (d && d.open) d.close(); }
  document.querySelector("[data-drawer-open]").addEventListener("click", function () { oeffnen(drawer); });
  drawer.querySelectorAll("[data-drawer-close]").forEach(function (b) { b.addEventListener("click", function () { schliessen(drawer); }); });
  drawer.addEventListener("click", function (e) { if (e.target.closest("a")) schliessen(drawer); });

  // Code kopieren
  document.querySelectorAll("[data-p-copy-code]").forEach(function (b) {
    b.addEventListener("click", function () {
      var code = b.closest("[data-p-code-block]").querySelector("code");
      var text = code.textContent;
      function ok() { b.textContent = "Kopiert ✓"; setTimeout(function () { b.textContent = "Code kopieren"; }, 1500); }
      function markieren() {
        var r = document.createRange(); r.selectNodeContents(code);
        var sel = getSelection(); sel.removeAllRanges(); sel.addRange(r);
        b.textContent = "Markiert – Strg+C";
        setTimeout(function () { b.textContent = "Code kopieren"; }, 2500);
      }
      try { navigator.clipboard.writeText(text).then(ok, markieren); } catch (e) { markieren(); }
    });
  });

  // Suche ueber alle Seiten und Abschnitte
  var index = [];
  seiten.forEach(function (s) {
    var abschnitt = { titel: s.dataset.titel, ziel: s.dataset.page, text: "" };
    var teile = [abschnitt];
    Array.prototype.forEach.call(s.querySelector(".docs-prose").children, function (el) {
      if (/^H[23]$/.test(el.tagName) && el.id) { abschnitt = { titel: s.dataset.titel + " › " + el.textContent, ziel: el.id, text: "" }; teile.push(abschnitt); }
      else abschnitt.text += " " + el.textContent;
    });
    teile.forEach(function (t) { t.suche = (t.titel + " " + t.text).toLowerCase(); index.push(t); });
  });
  function auszug(text, wort) {
    var i = text.toLowerCase().indexOf(wort);
    if (i < 0) return text.trim().slice(0, 90);
    return (i > 30 ? "… " : "") + text.slice(Math.max(0, i - 30), i + 70).trim() + " …";
  }
  function suchen() {
    var q = eingabe.value.trim().toLowerCase();
    treffer.innerHTML = "";
    if (!q) { status.textContent = "Suchbegriff eingeben"; return; }
    var woerter = q.split(/\s+/);
    var liste = index.map(function (t) {
      var p = 0;
      for (var k = 0; k < woerter.length; k++) {
        if (t.suche.indexOf(woerter[k]) < 0) return null;
        p += t.titel.toLowerCase().indexOf(woerter[k]) >= 0 ? 3 : 1;
      }
      return { t: t, p: p };
    }).filter(Boolean).sort(function (a, b) { return b.p - a.p; }).slice(0, 12);
    status.textContent = liste.length ? liste.length + " Treffer" : "Nichts gefunden – anderes Wort probieren";
    liste.forEach(function (x) {
      var li = document.createElement("li");
      li.innerHTML = '<button type="button" class="docs-search-result"><strong>' + esc(x.t.titel) + "</strong><span>" + esc(auszug(x.t.text, woerter[0])) + "</span></button>";
      li.firstChild.addEventListener("click", function () { schliessen(suche); location.hash = x.t.ziel; });
      treffer.appendChild(li);
    });
  }
  eingabe.addEventListener("input", suchen);
  eingabe.addEventListener("keydown", function (e) {
    if (e.key === "Enter") { var b = treffer.querySelector("button"); if (b) b.click(); }
  });
  document.querySelector("[data-search-open]").addEventListener("click", function () { oeffnen(suche); eingabe.focus(); });
  document.querySelector("[data-search-close]").addEventListener("click", function () { schliessen(suche); });
  document.addEventListener("keydown", function (e) {
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") { e.preventDefault(); oeffnen(suche); eingabe.focus(); }
  });
})();
