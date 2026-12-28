# Design : MonPanier

Tâche n°1 : noter un produit et voir s'il est en promo.
Contexte d'usage : une main, au magasin ou dans le canapé, quelques secondes.
Lecture Android : utilitaire grand public, ambiance rayon de supermarché, posture Android natif. Expression 5, mouvement 2, densité 4.
Matière et geste signature : l'étiquette de rayon posée sur son rail. Elle devient jaune, prix énorme, quand la promo est là. Rien d'autre n'est jaune.
Onglets : « Courses » et « Autres achats », en haut, au toucher ou en glissant le doigt. L'onglet choisi repose sur un rail plein, l'autre sur un filet.
Autres achats : la même étiquette sur son rail, sans aucune couleur de promo. Le prix est gros, la baisse ou la hausse est écrite en euros, le stock en toutes lettres.
Dose d'organique (0-3) : 1
Couleurs (clair / sombre) :
- fond #e9eeec / #101a17, surface #fbfdfc / #1b2824, une ligne sur deux #f1f6f3 / #21302b
- texte #14251f / #e8f0ec, texte second #4a5f57 / #a9bbb4, filet #6d8178 / #789088, rail #b4c2bc / #3d4f48
- accent #173f35 / #a9dcc8, promo #ffd21f avec texte #1b1a10 dans les deux modes, France #1f4b99 avec texte blanc (trait #8fb4f5 en sombre), erreur #a3261b / #ffb1a6
Polices : Sofia Sans Extra Condensed (titres et prix), Sofia Sans (texte)
Rayons par rôle : 6 pour ce qui se touche, 0 pour les étiquettes, 14 en bas à droite pour une promo
Tailles d'affichage : normale, ou réduite au choix dans les Réglages (une ligne par article, détail au toucher).
Espacements : 4, 8, 12, 16, 24. Marge d'écran 20.
Mouvement : retour au toucher seulement.
Ton des textes : « Le rayon est vide. », « Pas de promo pour le moment. », « Votre produit n'est pas cité mot pour mot : à vérifier. »
Interdits propres à cette appli : jaune hors promo belge, bleu hors promo française, bleu sans le mot « France », jaune ou bleu dans « Autres achats » ; présenter une promo incertaine comme sûre ; prix sans enseigne ni date quand la source les donne.
Demandes de l'utilisateur : confirmation avant de retirer un article, en plus de « Annuler » après coup.
Choix refusés par l'utilisateur, et pourquoi : aucun pour l'instant.
