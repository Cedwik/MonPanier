// Serveur du site (Cloudflare Workers). PrijsProfeet n'accepte pas les appels venant d'une page web :
// ce relais, réservé au site, pose la question à sa place. Tout le reste est servi depuis site/.
const SOURCE = "https://www.prijsprofeet.be/api/v1/search";
const UNE_HEURE = 3600;

export default {
  async fetch(requete, env, contexte) {
    const url = new URL(requete.url);
    if (url.pathname !== "/api/promos") return env.ASSETS.fetch(requete);
    // Les conditions de la source interdisent d'en faire une API ouverte à d'autres sites.
    if (requete.method !== "GET" || requete.headers.get("Sec-Fetch-Site") !== "same-origin") {
      return new Response("Réservé au site MonPanier.", { status: 403 });
    }
    const q = (url.searchParams.get("q") ?? "").trim().toLowerCase();
    const statut = url.searchParams.get("statut");
    const page = Number(url.searchParams.get("page") ?? 1);
    if (!q || q.length > 100 || !["active", "upcoming"].includes(statut) || ![1, 2, 3].includes(page)) {
      return new Response("Demande incomplète.", { status: 400 });
    }
    const cible = `${SOURCE}?${new URLSearchParams({ q, promotion_status: statut, page_size: "100", page: String(page) })}`;
    const connue = await caches.default.match(cible);
    if (connue) return connue;
    const reponse = await fetch(cible, { headers: { "User-Agent": "MonPanier/1.0" } });
    if (!reponse.ok) return new Response("La source n'a pas répondu.", { status: 502 });
    const sortie = new Response(await reponse.text(), {
      headers: { "Content-Type": "application/json", "Cache-Control": `public, max-age=${UNE_HEURE}` },
    });
    contexte.waitUntil(caches.default.put(cible, sortie.clone()));
    return sortie;
  },
};
