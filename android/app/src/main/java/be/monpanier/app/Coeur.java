package be.monpanier.app;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Règles de correspondance, identiques à celles de site/coeur.js. tests/cas.json vérifie les deux. */
final class Coeur {
    private Coeur() {}

    static final List<String> ENSEIGNES = List.of("Albert Heijn", "Aldi", "Bio-Planet", "Carrefour", "Colruyt",
            "Delhaize", "Intermarché", "Jumbo", "Lidl", "Spar");

    private static final Set<String> MOTS_VIDES = ensemble(
            "a au aux d de des du en et l la le les un une avec n no nr met van het een the of ou");
    private static final Set<String> MOTS_DE_GAMME = ensemble(
            "assortiment gamme gamma alle tous toutes producten produits");
    private static final Set<String> FAUX_AMIS = Set.of("pindakaas", "halfvolle");

    // Les folders belges sont surtout en néerlandais : chaque ligne réunit des mots équivalents.
    private static final List<List<String>> EQUIVALENTS = new ArrayList<>();
    static {
        for (String ligne : new String[] {
                "bio biologique biologisch biologische biologici biologico organic",
                "pate pates pasta", "lait melk", "beurre boter", "fromage kaas", "cafe koffie", "peche peches perzik perziken peach", "citron citroen lemon", "grain grains bonen koffiebonen", "moulu moulue gemalen", "the thee",
                "huile olie", "olive olives olijf olijven olijfolie", "riz rijst", "pain brood",
                "oeuf oeufs ei eieren", "poulet kip kipfilet", "jambon ham", "saumon zalm", "thon tonijn",
                "biere bier", "vin wijn", "eau water", "sucre suiker", "farine bloem", "chocolat chocolade",
                "yaourt yoghurt", "creme room", "pomme pommes appel appels", "banane bananen banaan",
                "tomate tomates tomaat tomaten", "terre aardappel aardappelen", "frites frieten friet",
                "couche couches luier luiers", "lessive wasmiddel", "vaisselle afwasmiddel vaatwas vaatwastabletten",
                "shampooing shampoo", "dentifrice tandpasta", "toilette toiletpapier", "glace ijs roomijs",
                "biscuit biscuits koek koeken koekjes", "jus sap sinaasappelsap", "confiture confituur",
                "miel honing", "viande vlees", "hache gehakt", "crevette crevettes garnalen", "legumes groenten",
                "fraise fraises aardbei aardbeien", "complet complete integrale volkoren", "entier volle",
        }) EQUIVALENTS.add(Arrays.asList(ligne.split(" ")));
    }
    private static final Set<String> NEERLANDAIS = ensemble(
            "biologisch pasta melk boter kaas koffie thee olie olijf rijst brood eieren kip ham zalm tonijn bier wijn "
            + "water suiker bloem chocolade yoghurt room appel banaan tomaat aardappel frieten luiers wasmiddel "
            + "afwasmiddel shampoo tandpasta toiletpapier ijs koekjes sap confituur honing vlees gehakt garnalen "
            + "groenten aardbeien volkoren volle bonen gemalen perzik citroen");

    // Un folder annonce souvent « pasta De Cecco » sans citer chaque forme de pâtes.
    private static final Set<String> FORMES_DE_PATES = ensemble("spaghetti penne fusilli rigatoni tagliatelle "
            + "linguine farfalle macaroni lasagne capellini conchiglie orecchiette");

    private static Set<String> ensemble(String mots) {
        return new HashSet<>(Arrays.asList(mots.split(" ")));
    }

    static String normaliser(String texte) {
        if (texte == null) return "";
        return Normalizer.normalize(texte, Normalizer.Form.NFD).replaceAll("[\\u0300-\\u036f]", "")
                .replaceAll("[œŒ]", "oe").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").trim();
    }

    static String cleEnseigne(String nom) {
        // La source écrit « albert_heijn_be » pour la Belgique.
        return normaliser(nom).replaceAll(" be$", "").replace(" ", "");
    }

    static List<String> mots(String texte) {
        List<String> r = new ArrayList<>();
        for (String m : normaliser(texte).split(" ")) if (!m.isEmpty() && !MOTS_VIDES.contains(m)) r.add(m);
        return r;
    }

    private static String singulier(String m) {
        return m.length() > 3 && m.endsWith("s") ? m.substring(0, m.length() - 1) : m;
    }

    private static List<String> variantes(String mot) {
        for (List<String> g : EQUIVALENTS) if (g.contains(mot)) return g;
        return List.of(mot);
    }

    private static boolean present(String mot, List<String> nom) {
        for (String v : variantes(mot)) {
            for (String n : nom) {
                if (singulier(n).equals(singulier(v))) return true;
                // Mots composés néerlandais : « volkorenbrood » est un « brood ».
                if (v.length() >= 4 && n.endsWith(v) && !FAUX_AMIS.contains(n)) return true;
            }
        }
        return false;
    }

    private static boolean estNuance(String mot) {
        return Character.isDigit(mot.charAt(0)) || variantes(mot).get(0).equals("bio");
    }

    /** POSSIBLE signifie : à vérifier en magasin. */
    static Promo.Niveau comparer(Attente a, Promo p) {
        if (!a.enseignes().isEmpty()
                && a.enseignes().stream().noneMatch(e -> cleEnseigne(e).equals(cleEnseigne(p.enseigne())))) return null;
        if (a.prixMax() != null && p.prix() != null && p.prix() > a.prixMax()) return null;

        List<String> nom = mots(p.marque() + " " + p.nom());
        if (p.bio()) nom.add("bio");
        List<String> marque = mots(a.marque());
        for (String m : marque) {
            if (nom.stream().noneMatch(n -> singulier(n).equals(singulier(m)))) return null;
        }
        List<String> absents = new ArrayList<>();
        int importants = 0;
        for (String m : mots(a.produit())) {
            if (marque.contains(m)) continue;
            if (!estNuance(m)) importants++;
            if (!present(m, nom)) absents.add(m);
        }
        if (absents.isEmpty()) return Promo.Niveau.EXACT;

        absents.removeIf(Coeur::estNuance);
        if (absents.isEmpty()) return Promo.Niveau.POSSIBLE;
        if (marque.isEmpty()) return null;
        boolean annonceGenerale = nom.stream().anyMatch(MOTS_DE_GAMME::contains);
        boolean memeFamille = FORMES_DE_PATES.containsAll(absents) && present("pasta", nom);
        // Un nom choisi dans la liste est plus long que celui d'un folder : la moitié des mots suffit pour signaler.
        boolean moitie = absents.size() * 2 <= importants;
        return annonceGenerale || memeFamille || moitie ? Promo.Niveau.POSSIBLE : null;
    }

    /** Textes à chercher : la marque si elle est connue, sinon le produit, en français puis en néerlandais. */
    static List<String> requetes(Attente a) {
        if (!mots(a.marque()).isEmpty()) return List.of(normaliser(a.marque()));
        List<String> base = mots(a.produit());
        base.removeIf(Coeur::estNuance);
        if (base.isEmpty()) base = mots(a.produit());
        List<String> traduits = new ArrayList<>();
        for (String m : base) {
            List<String> groupe = variantes(m);
            traduits.add(groupe.stream().filter(NEERLANDAIS::contains).findFirst().orElse(groupe.get(0)));
        }
        Set<String> r = new LinkedHashSet<>(List.of(String.join(" ", base)));
        r.add(String.join(" ", traduits));
        r.remove("");
        return new ArrayList<>(r);
    }

    private static Double nombre(JSONObject o, String cle) {
        double v = o.optDouble(cle);
        return Double.isNaN(v) ? null : v;
    }

    private static String texte(JSONObject o, String cle) {
        return o.isNull(cle) ? "" : o.optString(cle);
    }

    private static String jour(JSONObject o, String cle) {
        String v = texte(o, cle);
        return v.length() < 10 ? null : v.substring(0, 10);
    }

    /** Le prix annoncé est un prix par pièce : il ne vaut souvent que pour plusieurs achats ou avec une carte. */
    private static String condition(JSONObject o) {
        int lot = o.optInt("multi_buy_quantity", texte(o, "promotion_type").equals("one_plus_one") ? 2 : 0);
        String carte = texte(o, "card_required");
        List<String> r = new ArrayList<>();
        if (lot > 1) r.add("par pièce, pour " + lot + " achetés");
        if (!carte.isEmpty()) r.add("avec la carte " + carte);
        return String.join(", ", r);
    }

    /** Renvoie null si la ligne n'est pas une promotion en cours ou à venir. */
    static Promo lirePromo(JSONObject o, String aujourdhui) {
        Double prix = nombre(o, "price");
        Double avant = nombre(o, "original_price");
        String fin = jour(o, "valid_until");
        String debut = jour(o, "valid_from");
        if (fin != null && fin.compareTo(aujourdhui) < 0) return null;
        String statut = texte(o, "promotion_status");
        boolean baisse = prix != null && avant != null && avant > prix;
        if (statut.isEmpty() ? !baisse && texte(o, "promotion_type").isEmpty()
                : !statut.equals("active") && !statut.equals("upcoming")) return null;
        Double reduction = nombre(o, "savings_percentage");
        if (reduction == null && baisse) reduction = (1 - prix / avant) * 100;
        String nom = texte(o, "name");
        // product_id contient la date du relevé : seul base_product_id reste le même d'un jour à l'autre.
        String id = texte(o, "base_product_id");
        if (id.isEmpty()) id = texte(o, "product_id");
        if (id.isEmpty()) id = texte(o, "id");
        if (id.isEmpty()) id = texte(o, "retailer") + "-" + nom;
        JSONArray regimes = o.optJSONArray("dietary_tags");
        boolean bio = false;
        for (int i = 0; regimes != null && i < regimes.length(); i++) bio |= "bio".equals(regimes.optString(i));
        String lien = texte(o, "product_url");
        return new Promo(id + "|" + (fin == null ? "" : fin), nom, texte(o, "brand"), nomEnseigne(texte(o, "retailer")),
                prix, baisse ? avant : null, reduction == null || reduction == 0 ? null : (int) Math.round(reduction),
                debut, fin, statut.equals("upcoming") || (debut != null && debut.compareTo(aujourdhui) > 0), bio,
                texte(o, "quantity"), condition(o), lien.startsWith("https://") ? lien : null, null);
    }

    static String nomEnseigne(String cle) {
        for (String e : ENSEIGNES) if (cleEnseigne(e).equals(cleEnseigne(cle))) return e;
        return cle;
    }

    /** Promotions qui répondent à l'attente, les plus sûres et les plus fortes d'abord. */
    static List<Promo> trouver(Attente a, List<Promo> promos) {
        List<Promo> r = new ArrayList<>();
        Set<String> vues = new HashSet<>();
        for (Promo p : promos) {
            Promo.Niveau n = comparer(a, p);
            if (n != null && vues.add(p.cle())) r.add(p.avec(n));
        }
        r.sort(Comparator.comparing(Promo::niveau).thenComparing(Promo::aVenir)
                .thenComparing(p -> p.reduction() == null ? 0 : -p.reduction()));
        return r;
    }

    static boolean memeAttente(Attente a, Attente b) {
        return mots(a.produit()).equals(mots(b.produit())) && mots(a.marque()).equals(mots(b.marque()));
    }

    static JSONObject versJson(Attente a) throws JSONException {
        return new JSONObject().put("produit", a.produit()).put("marque", a.marque())
                .put("prixMax", a.prixMax() == null ? JSONObject.NULL : a.prixMax())
                .put("enseignes", new JSONArray(a.enseignes()));
    }

    static Attente depuisJson(JSONObject o) {
        List<String> enseignes = new ArrayList<>();
        JSONArray liste = o.optJSONArray("enseignes");
        for (int i = 0; liste != null && i < liste.length(); i++) {
            if (ENSEIGNES.contains(liste.optString(i))) enseignes.add(liste.optString(i));
        }
        String id = texte(o, "id");
        return new Attente(id.isEmpty() ? UUID.randomUUID().toString() : id, limiter(texte(o, "produit"), 80),
                limiter(texte(o, "marque"), 60), nombre(o, "prixMax"), enseignes);
    }

    private static String limiter(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** Même format de lien que le site : la liste passe d'un appareil à l'autre sans compte ni serveur. */
    static String exporter(List<Attente> attentes) throws JSONException {
        JSONArray t = new JSONArray();
        for (Attente a : attentes) t.put(versJson(a));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(t.toString().getBytes(StandardCharsets.UTF_8));
    }

    static List<Attente> importer(String texte) throws JSONException {
        Matcher m = Pattern.compile("liste=([\\w-]+)").matcher(texte);
        byte[] octets;
        try {
            octets = Base64.getUrlDecoder().decode(m.find() ? m.group(1) : texte.trim());
        } catch (IllegalArgumentException e) {
            throw new JSONException("liste illisible");
        }
        JSONArray t = new JSONArray(new String(octets, StandardCharsets.UTF_8));
        List<Attente> r = new ArrayList<>();
        for (int i = 0; i < t.length(); i++) {
            JSONObject o = t.optJSONObject(i);
            if (o != null && !mots(texte(o, "produit")).isEmpty()) r.add(depuisJson(o));
        }
        return r;
    }
}
