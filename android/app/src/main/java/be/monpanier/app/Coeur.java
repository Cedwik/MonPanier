package be.monpanier.app;

import android.net.Uri;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

    static final List<String> ENSEIGNES_FRANCE = List.of("Auchan", "Casino", "E.Leclerc", "Franprix", "Monoprix", "Super U");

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
                .replaceAll("[^a-z0-9]+", " ")
                // « n12 » s'écrit aussi « n° 12 ».
                .replaceAll("\\bn(?=\\d)", "n ").trim();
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
        for (List<String> g : EQUIVALENTS) if (g.contains(mot) || g.contains(singulier(mot))) return g;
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

    // En France, le relevé porte le nom du magasin : « Carrefour City », « Centre Commercial E.Leclerc ».
    private static boolean memeEnseigne(String nom, Promo p) {
        String cle = cleEnseigne(p.enseigne());
        return p.enFrance() ? cle.contains(cleEnseigne(nom)) : cle.equals(cleEnseigne(nom));
    }

    /** POSSIBLE signifie : à vérifier en magasin. */
    static Promo.Niveau comparer(Attente a, Promo p) {
        if (!a.enseignes().isEmpty()
                && a.enseignes().stream().noneMatch(e -> memeEnseigne(e, p))) return null;
        if (a.prixMax() != null && p.prix() != null && p.prix() > a.prixMax()) return null;

        String voulu = sansZeros(a.ean());
        String vu = sansZeros(p.ean());
        if (!voulu.isEmpty() && voulu.equals(vu)) return Promo.Niveau.EXACT;
        Promo.Niveau niveau = comparerNoms(a, p);
        // Même nom mais autre code : souvent un autre format, à vérifier.
        return niveau != null && !voulu.isEmpty() && !vu.isEmpty() ? Promo.Niveau.POSSIBLE : niveau;
    }

    private static String sansZeros(String code) {
        return code.replaceAll("^0+", "");
    }

    private static Promo.Niveau comparerNoms(Attente a, Promo p) {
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
        List<String> r = new ArrayList<>();
        if (!a.ean().isEmpty()) r.add(a.ean());
        r.addAll(requetesParNom(a));
        return r;
    }

    private static List<String> requetesParNom(Attente a) {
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
        return new Promo(id + "|" + (fin == null ? "" : fin), nom, texte(o, "brand"), texte(o, "ean"), nomEnseigne(texte(o, "retailer")), "BE", "",
                prix, baisse ? avant : null, reduction == null || reduction == 0 ? null : (int) Math.round(reduction),
                debut, fin, statut.equals("upcoming") || (debut != null && debut.compareTo(aujourdhui) > 0), bio,
                texte(o, "quantity"), condition(o), lien.startsWith("https://") ? lien : null, null);
    }

    static final int JOURS_RELEVES = 14;

    /** Relevé Open Prices : un prix vu en rayon par un client, sans date de fin connue. */
    static Promo lireReleve(JSONObject o) {
        JSONObject produit = o.optJSONObject("product");
        JSONObject lieu = o.optJSONObject("location");
        Double prix = nombre(o, "price");
        String vu = jour(o, "date");
        if (produit == null || lieu == null || prix == null || vu == null || !texte(o, "currency").equals("EUR")) return null;
        String nom = texte(produit, "product_name");
        if (nom.isEmpty()) return null;
        Double avant = nombre(o, "price_without_discount");
        boolean baisse = avant != null && avant > prix;
        String enseigne = texte(lieu, "osm_brand");
        if (enseigne.isEmpty()) enseigne = texte(lieu, "osm_name");
        String condition = switch (texte(o, "discount_type")) {
            case "QUANTITY" -> "pour plusieurs achetés";
            case "LOYALTY_PROGRAM" -> "avec la carte du magasin";
            default -> "";
        };
        JSONArray labels = produit.optJSONArray("labels_tags");
        boolean bio = false;
        for (int i = 0; labels != null && i < labels.length(); i++) bio |= "en:organic".equals(labels.optString(i));
        String code = texte(o, "product_code");
        return new Promo("fr-" + code + "-" + texte(o, "location_id") + "|" + LocalDate.parse(vu).plusDays(JOURS_RELEVES),
                nom, texte(produit, "brands"), code, enseigne.isEmpty() ? "Magasin" : enseigne,
                texte(lieu, "osm_address_country_code").equals("BE") ? "BE" : "FR",
                texte(lieu, "osm_address_city"), prix, baisse ? avant : null,
                baisse ? (Integer) (int) Math.round((1 - prix / avant) * 100) : null, vu, null, false, bio,
                texte(produit, "quantity"), condition, null, null);
    }

    /** Recherche dans les catalogues français de Bonial : leurs adresses par marque ne se devinent pas à coup sûr. */
    static String lienCatalogues(Attente a, String enseigne) {
        return "https://www.google.com/search?q="
                + Uri.encode("site:bonial.fr promo " + (enseigne.isEmpty() ? "" : enseigne + " ") + (a.marque().isEmpty() ? a.produit() : a.marque()));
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

    static final int JOURS_NORMAUX = 180;

    record Contenance(String base, double valeur) {
        boolean egale(Contenance c) {
            return base.equals(c.base) && Math.abs(valeur - c.valeur) < 0.01 * c.valeur;
        }
    }

    private static final Pattern CONTENANCE = Pattern.compile("(?:(\\d+)\\s*[x×*]\\s*)?(\\d+(?:[.,]\\d+)?)\\s*"
            + "(kg|gram|gr|g|ml|cl|dl|liter|litres?|l|stuks?|st|pi[eè]ces?|pcs)(?![a-z])", Pattern.CASE_INSENSITIVE);

    /** Contenance en grammes, millilitres ou pièces : « 6 x 1,5 l » vaut 9000 ml. null si elle ne se lit pas. */
    static Contenance contenance(String quantite) {
        Matcher m = CONTENANCE.matcher(quantite);
        if (!m.find()) return null;
        String unite = m.group(3).toLowerCase(Locale.ROOT);
        String base = unite.equals("kg") || unite.startsWith("g") ? "g"
                : unite.matches("ml|cl|dl|l.*") ? "ml" : "piece";
        int facteur = unite.equals("kg") || unite.startsWith("l") ? 1000 : unite.equals("cl") ? 10 : unite.equals("dl") ? 100 : 1;
        int lot = m.group(1) == null ? 1 : Math.max(1, Integer.parseInt(m.group(1)));
        return new Contenance(base, lot * Double.parseDouble(m.group(2).replace(',', '.')) * facteur);
    }

    /**
     * Prix hors promo connus pour ce produit (« debut » est le jour où le prix a été vu) :
     * le prix d'avant de chaque promo, les relevés en rayon, et ceux déjà notés depuis six mois.
     */
    static List<Promo> prixNormaux(Attente a, List<Promo> promos, List<Promo> releves, List<Promo> anciens, String aujourdhui) {
        Attente voulu = new Attente(a.id(), a.produit(), a.marque(), a.ean(), null, a.enseignes());
        List<Promo> lus = new ArrayList<>(anciens);
        for (Promo p : trouver(voulu, promos)) {
            if (p.prixAvant() != null) lus.add(p.normale(p.prixAvant(), p.enFrance() ? p.debut() : aujourdhui, p.niveau()));
        }
        for (Promo p : releves) {
            if (a.enseignes().isEmpty() || a.enseignes().stream().anyMatch(e -> memeEnseigne(e, p))) {
                lus.add(p.normale(p.prix(), p.debut(), Promo.Niveau.EXACT));
            }
        }
        String limite = LocalDate.parse(aujourdhui).minusDays(JOURS_NORMAUX).toString();
        Map<String, Promo> parMagasin = new LinkedHashMap<>();
        for (Promo p : lus) {
            String cle = String.join("|", p.pays(), p.enseigne(), p.ville(), p.ean().isEmpty() ? p.nom() : p.ean());
            Promo connu = parMagasin.get(cle);
            if (p.debut().compareTo(limite) >= 0 && (connu == null || p.debut().compareTo(connu.debut()) >= 0)) parMagasin.put(cle, p);
        }
        return new ArrayList<>(parMagasin.values());
    }

    /** Le prix normal le moins cher : pour la même contenance que cette promo, ou au kilo ou au litre sans promo. */
    static Promo moinsCher(List<Promo> normaux, Promo promo) {
        if (promo != null) {
            Contenance voulue = contenance(promo.quantite());
            return normaux.stream().filter(n -> {
                if (n.memeMagasin(promo) && n.ean().equals(promo.ean()) && n.nom().equals(promo.nom())) return true;
                Contenance lue = contenance(n.quantite());
                boolean egales = voulue != null && lue != null && voulue.egale(lue);
                if (n.estMonPrix()) return egales || voulue == null || lue == null;
                if (!promo.ean().isEmpty() && n.ean().equals(promo.ean())) return egales || voulue == null || lue == null;
                return egales && n.niveau() == Promo.Niveau.EXACT && promo.niveau() == Promo.Niveau.EXACT;
            }).min(Comparator.comparing(Promo::prix)).orElse(null);
        }
        List<Promo> surs = new ArrayList<>(normaux);
        surs.removeIf(n -> n.niveau() != Promo.Niveau.EXACT);
        for (Promo n : surs) {
            if (n.estMonPrix() && contenance(n.quantite()) == null) return n; // sans contenance, rien à comparer au kilo
        }
        List<Promo> mesures = new ArrayList<>(surs);
        mesures.removeIf(n -> contenance(n.quantite()) == null);
        return mesures.isEmpty() ? surs.stream().min(Comparator.comparing(Promo::prix)).orElse(null)
                : mesures.stream().min(Comparator.comparing(n -> n.prix() / contenance(n.quantite()).valeur())).orElse(null);
    }

    static boolean memeAttente(Attente a, Attente b) {
        return mots(a.produit()).equals(mots(b.produit())) && mots(a.marque()).equals(mots(b.marque()));
    }

    static JSONObject versJson(Attente a) throws JSONException {
        return new JSONObject().put("produit", a.produit()).put("marque", a.marque()).put("ean", a.ean())
                .put("prixMax", a.prixMax() == null ? JSONObject.NULL : a.prixMax())
                .put("prixNormal", a.prixNormal() == null ? JSONObject.NULL : a.prixNormal()).put("contenance", a.contenance())
                .put("enseignes", new JSONArray(a.enseignes()));
    }

    static Attente depuisJson(JSONObject o) {
        List<String> enseignes = new ArrayList<>();
        JSONArray liste = o.optJSONArray("enseignes");
        for (int i = 0; liste != null && i < liste.length(); i++) {
            String e = liste.optString(i);
            if (ENSEIGNES.contains(e) || ENSEIGNES_FRANCE.contains(e)) enseignes.add(e);
        }
        String id = texte(o, "id");
        String ean = lireCode(texte(o, "ean"));
        return new Attente(id.isEmpty() ? UUID.randomUUID().toString() : id, limiter(texte(o, "produit"), 80),
                limiter(texte(o, "marque"), 60), ean == null ? "" : ean, nombre(o, "prixMax"),
                nombre(o, "prixNormal"), limiter(texte(o, "contenance"), 20), enseignes);
    }

    // QR code « GS1 Digital Link » (https://…/01/05412345678908) ou Data Matrix (01 suivi de 14 chiffres).
    private static final Pattern LIEN_GS1 = Pattern.compile("/01/(\\d{8,14})(?!\\d)");
    private static final Pattern DATA_MATRIX = Pattern.compile("^(?:\\]\\w\\d)?\\(?01\\)?(\\d{14})");

    /** Code produit contenu dans un code-barres ou un QR code, ou null. */
    static String lireCode(String texte) {
        String code = texte.trim();
        if (!code.matches("\\d{8}|\\d{12,14}")) {
            Matcher lien = LIEN_GS1.matcher(code);
            Matcher matrice = DATA_MATRIX.matcher(code);
            if (lien.find()) code = lien.group(1);
            else if (matrice.find()) code = matrice.group(1);
            else return null;
        }
        int somme = 0;
        for (int i = 0; i < code.length(); i++) {
            somme += (code.charAt(code.length() - 1 - i) - '0') * (i % 2 == 1 ? 3 : 1);
        }
        if (somme % 10 != 0 || somme == 0) return null;
        return code.length() == 14 && code.startsWith("0") ? code.substring(1) : code;
    }

    private static final Pattern FORMATS = Pattern.compile("\\(.*?\\)|[®™©]|(\\d+\\s*x\\s*)?\\d+([.,]\\d+)?\\s*"
            + "(kg|g|gr|mg|ml|cl|dl|l|litres?|pi[eè]ces?|portions?|st)(?![\\p{L}\\d])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    // Les folders annoncent « Nutella », pas « Ferrero » : le nom du groupe ferait rater la promotion.
    private static final Pattern GROUPES = Pattern.compile("^(ferrero|nestle|unilever|henkel|procter|mondelez|l ?oreal"
            + "|mars|danone|kraft|pepsico|ab inbev|maroc|coke zero|coca cola (services|company))( |$)");

    record Fiche(String produit, String marque) {}

    /** Nom et marque utilisables, tirés d'une fiche Open Food Facts. */
    static Fiche lireFiche(JSONObject o) {
        String produit = propre(texte(o, "product_name_fr"));
        if (produit.isEmpty()) produit = propre(texte(o, "product_name"));
        produit = propre(FORMATS.matcher(produit).replaceAll(" ")).replaceAll("[\\s,;:/-]+$", "");
        // Fiche sans nom : la catégorie la plus précise (« Huiles d'olive ») dit déjà ce que c'est.
        JSONArray categories = o.optJSONArray("categories_tags_fr");
        for (int i = categories == null ? -1 : categories.length() - 1; i >= 0 && produit.isEmpty(); i--) {
            String c = categories.optString(i);
            if (!c.matches("^\\w\\w:.*")) produit = propre(FORMATS.matcher(c).replaceAll(" "));
        }
        if (criard(produit)) produit = produit.toLowerCase(Locale.FRENCH);
        if (!produit.isEmpty()) produit = produit.substring(0, 1).toUpperCase(Locale.FRENCH) + produit.substring(1);
        String nom = " " + normaliser(produit) + " ";
        String marque = "";
        for (String brute : propre(texte(o, "brands")).split(",")) {
            String m = brute.trim();
            if (m.isEmpty() || GROUPES.matcher(normaliser(m)).find()) continue;
            // La marque écrite dans le nom d'abord, puis la première.
            boolean ecrite = nom.contains(" " + normaliser(m) + " ");
            if (marque.isEmpty() || ecrite) marque = m;
            if (ecrite) break;
        }
        if (nom.trim().equals(normaliser(marque))) marque = "";
        if (criard(marque) || marque.equals(marque.toLowerCase(Locale.FRENCH))) {
            StringBuilder s = new StringBuilder(marque.toLowerCase(Locale.FRENCH));
            for (int i = 0; i < s.length(); i++) {
                if (i == 0 || s.charAt(i - 1) == ' ' || s.charAt(i - 1) == '-') {
                    s.setCharAt(i, Character.toUpperCase(s.charAt(i)));
                }
            }
            marque = s.toString();
        }
        return new Fiche(limiter(produit, 80), limiter(marque, 60));
    }

    private static String propre(String s) {
        return s.replaceAll("&quot;|[\"“”]", "").replace("&amp;", "&").replaceAll("\\s+", " ").trim();
    }

    private static boolean criard(String s) {
        return s.length() > 4 && s.equals(s.toUpperCase(Locale.FRENCH));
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
