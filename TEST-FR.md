# Kanarek FOSS personnalisé — version 1.0.0

Base : [travnie/Kanarek](https://github.com/travnie/Kanarek), commit 9f2b0893de449f5164520881238edf365e363fff (licence MIT conservée).

Validé par l'utilisateur sur Galaxy Z Fold avec Square Home : navigation par flèches, ouverture des articles, défilement automatique et widget épuré sans statut ni bouton de rafraîchissement.

Version finale : `com.kanarek.personal`, version 1.0.0, code 100. Elle est distincte du Kanarek officiel et de la Preview ; Android ne transfère pas automatiquement leurs réglages. Les versions suivantes doivent garder ce même identifiant et la même clé de signature.

Le workflow compile uniquement l'APK FOSS release non signé et exécute les tests du widget. La signature de production est réalisée hors GitHub avec une clé privée dédiée, jamais dans le dépôt. Aucune publication GitHub Release automatique et aucun déploiement Worker.

Apparence configurable par widget : bouton d’actualisation, heure de mise à jour (masqués par défaut) et flèches de navigation (visibles par défaut sur les tailles moyenne et grande). Le rafraîchissement automatique reste actif.

## Validation finale — 21 décembre 2026

- Version 1.0.0 installée et validée par l'utilisateur sur son téléphone.
- Compilation FOSS release et tests WidgetRemoteViewsTest réussis : [workflow #4](https://github.com/ntls2000/Kanarek/actions/runs/50785718555).
- Sources exactes de l'APK : commit `c4acd14259238e93e542306b80a483a143f213a1`.
- Livrable : Kanarek-FOSS-v1.0.0.apk, 11 732 870 octets.
- SHA-256 APK : `68d63beb692f2d7136457f3b67e70b66656b1ab057f7a655b27b0d60edc1a845`.
- Signature Android v2 et v3 vérifiée ; SHA-256 du certificat : `b9333586f82b9c201e0a2e181ece727e253d4545245897b89bed5821678dc271`.
- Certificat public : [docs/kanarek-personal-signing-certificate.pem](docs/kanarek-personal-signing-certificate.pem). Clé privée sauvegardée hors du dépôt.

État : **version stable validée**. Pour une future mise à jour, augmenter versionCode, conserver l'identifiant et signer avec la même clé privée.

## 1.0.2 — cache d'affichage résilient

Le service RemoteViews ne télécharge plus d'images : le worker les précharge en arrière-plan, avec des délais et une concurrence bornés. Le widget conserve un dernier jeu d'articles non vide par widget, y compris au redémarrage du processus, et ne le supprime qu'en cas de changement des flux sélectionnés. Le contenu existant reste visible pendant le rafraîchissement ; une vue de chargement personnalisée réutilise un article préalablement mis en cache si disponible. Identifiant, signature et réglages 1.0.1 conservés. À valider sur téléphone, notamment hors connexion.
