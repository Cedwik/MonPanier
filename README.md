# MonPanier

Notez les produits que vous attendez en promotion. MonPanier cherche dans dix enseignes belges
(Albert Heijn, Aldi, Bio-Planet, Carrefour, Colruyt, Delhaize, Intermarché, Jumbo, Lidl, Spar)
et montre où ils sont en promo.

- `site/` : le site, sans étape de compilation. Il cherche les promos quand on l'ouvre.
- `serveur.js` et `wrangler.jsonc` : son hébergement sur Cloudflare Workers. PrijsProfeet refuse les appels d'une page web, ce relais les fait à sa place.
- `android/` : l'application, en Java. Elle vérifie environ deux fois par jour et envoie une notification.
- `tests/cas.json` : les règles de correspondance, vérifiées à l'identique sur le site et dans l'application.

- `site/donnees/catalogue.json` : produits et marques proposés pendant la saisie, préparés par `node outils/catalogue.mjs`.

On peut aussi scanner le code-barres ou le QR code d'un emballage. Le code est cherché chez Open Food Facts,
puis gardé : une promo qui porte le même code est sûre. Dans l'application, le viseur est celui des services
Google Play. Sur le site, le bouton n'apparaît que si le navigateur sait lire un code (Chrome sur Android).

La liste reste sur l'appareil : sans compte. Un code, dans les Réglages, la copie d'un appareil à l'autre.

## Une étiquette jaune ou en pointillés

- **Jaune** : tous les mots du produit sont dans l'annonce.
- **Pointillés** : la marque correspond, mais l'annonce est générale (« pasta De Cecco ») ou ne cite pas un détail comme « bio ». À vérifier en magasin.

## Prix normal

Sous chaque promo : le prix hors promo le moins cher connu pour la même contenance, et l'écart. Il vient du prix d'avant des
promos (PrijsProfeet), des relevés en rayon d'Open Prices pour le code-barres, et de ceux que l'appareil a déjà vus depuis six
mois. Le prix en rayon de tout l'assortiment belge existe chez PrijsProfeet, mais dans une formule payante : une enseigne qui n'a
jamais eu ce produit en promo peut donc manquer. L'utilisateur peut écrire lui-même un prix normal et sa contenance ; ce prix
entre dans la comparaison comme les autres.

## Pays

Belgique et France s'activent séparément dans les Réglages. Les promos françaises sont en bleu et viennent
d'[Open Prices](https://prices.openfoodfacts.org/) (licence ODbL) : des clients relèvent les prix en rayon. C'est libre mais
clairsemé, environ 70 promos en deux semaines pour toute la France fin 2026. Aucune source ouverte des folders français
n'a été trouvée ; chaque produit porte donc des liens de recherche dans les catalogues Auchan, E.Leclerc ou tous (Bonial), sans rien en recopier.

## Autres achats

Dans l'application seulement, un second onglet suit le prix de produits hors nourriture (disque, NAS, RAM). Les prix viennent
de [changedetection.io](https://github.com/dgtlmoon/changedetection.io) (API essayée avec la version 0.71.5), que chacun installe
chez soi, par exemple sur un Zima. Il envoie aussi les alertes ; l'application lit, ajoute et retire.

- L'adresse et la clé API s'écrivent dans les Réglages. Elles restent sur le téléphone : ni dans ce dépôt, ni dans le code de
  partage de la liste, ni dans la sauvegarde Android (`res/xml/sauvegarde*.xml`).
- Le port 5005 est ajouté si l'adresse n'en donne pas. Une adresse `https://` est acceptée, par exemple derrière Tailscale.
- Android bloque le HTTP simple et ne sait pas l'autoriser pour le seul réseau local. Il est donc permis dans toute l'application
  (`res/xml/reseau.xml`), sauf pour les sources publiques de prix, tenues au HTTPS. En HTTP, la clé circule en clair sur le Wi-Fi.
- Zima injoignable : les derniers prix lus restent affichés, avec leur date.
- Le prix souhaité est `price_change_min`. Envoyé seul, il efface les réglages par défaut et plus rien n'est signalé :
  `follow_price_changes` et `in_stock_processing` partent toujours avec lui.

## Source des promotions belges

[PrijsProfeet](https://www.prijsprofeet.be/), accès public et sans clé. Ses conditions demandent de :

- citer PrijsProfeet, avec un lien, sur chaque écran qui montre ses données ;
- ne pas garder un prix affiché plus de 24 heures ;
- ne jamais publier ses données dans ce dépôt ni dans une autre API.

## Travailler dessus

```
node --test                                   # règles de correspondance
npx wrangler dev                              # le site et son relais, sur http://localhost:8787
cd android && ./gradlew testDebugUnitTest lintDebug assembleDebug
```

Pour un APK signé : `MONPANIER_KEYSTORE=… MONPANIER_KEYSTORE_PASSWORD=… ./gradlew assembleRelease`.
La clé ne doit jamais entrer dans le dépôt, et il faut toujours la même pour que les mises à jour s'installent.

Catalogue de noms : [Open Food Facts](https://be.openfoodfacts.org/), Open Beauty Facts et Open Products Facts,
sous [licence ODbL](https://opendatacommons.org/licenses/odbl/1-0/). Le fichier dérivé reste sous cette licence.

Police : Sofia Sans, licence OFL (`site/polices/LICENCE-OFL.txt`).
