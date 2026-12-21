# Kanarek — version FOSS de test

Base : [travnie/Kanarek](https://github.com/travnie/Kanarek), commit 9f2b0893de449f5164520881238edf365e363fff (licence MIT conservée).

Correctifs expérimentaux : navigation relative via RemoteViews complète, cible de clic enfant couvrant l'article, traduction française des commandes du widget, masquage du statut et du bouton Actualiser. Le rafraîchissement automatique reste actif.

L'APK Preview utilise com.kanarek.preview et une signature de développement : il ne remplace pas l'application originale. Ajouter un nouveau widget, puis tester le défilement automatique, les deux flèches, l'ouverture d'un article et l'actualisation automatique. Une nouvelle compilation peut nécessiter la désinstallation de l'ancienne Preview si la clé de développement change.

GitHub Actions compile uniquement la variante FOSS Preview, sans publier de release ni déployer le Worker. Les workflows amont sont conservés sans exécution dans .github/upstream-workflows.
