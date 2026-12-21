# Kanarek FOSS personnalisé — version 1.0.0

Base : [travnie/Kanarek](https://github.com/travnie/Kanarek), commit 9f2b0893de449f5164520881238edf365e363fff (licence MIT conservée).

Validé par l'utilisateur sur Galaxy Z Fold avec Square Home : navigation par flèches, ouverture des articles, défilement automatique et widget épuré sans statut ni bouton de rafraîchissement.

Version finale : `com.kanarek.personal`, version 1.0.0, code 100. Elle est distincte du Kanarek officiel et de la Preview ; Android ne transfère pas automatiquement leurs réglages. Les versions suivantes doivent garder ce même identifiant et la même clé de signature.

Le workflow compile uniquement l'APK FOSS release non signé et exécute les tests du widget. La signature de production est réalisée hors GitHub avec une clé privée dédiée, jamais dans le dépôt. Aucune publication GitHub Release automatique et aucun déploiement Worker.

Apparence configurable par widget : bouton d’actualisation, heure de mise à jour (masqués par défaut) et flèches de navigation (visibles par défaut sur les tailles moyenne et grande). Le rafraîchissement automatique reste actif.
