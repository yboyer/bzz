# Bzz

Bzz associe un motif de vibration à chaque groupe d’applications. Android 9 ou une version plus récente est nécessaire. L’interface suit la langue et le thème du téléphone. Elle utilise l’anglais si la langue choisie est différente du français.

## Installation et premier essai

1. Installe l’APK de test sur un téléphone Android.
2. Ouvre Bzz. Teste le motif Double. Android peut limiter les tests manuels.
3. Autorise Bzz à accéder aux notifications. Termine le guide.
4. Garde les vibrations Android actives. Vérifie que l’accueil affiche « Bzz actif ». Verrouille ton téléphone et demande à quelqu’un de t’envoyer un message.
5. Si tu reconnais le motif de Bzz en plus de la vibration Android, ouvre les réglages de Bzz. Appuie sur « Réglages des vibrations ». Règle la vibration des notifications à zéro. Garde la vibration multimédia au-dessus de zéro. Ce réglage concerne toutes les applications. Rétablis le niveau précédent si tu désactives Bzz ou si tu ne ressens plus les alertes.
6. Consulte l’historique dans Bzz. « Demande envoyée » indique que Bzz a demandé la vibration à Android. Le système peut encore la bloquer.

Les brouillons de motifs restent sur le téléphone. Ouvre de nouveau le motif ou choisis « Créer un motif » pour reprendre un brouillon. Seuls les motifs enregistrés figurent dans les sauvegardes JSON.

Pour changer les applications d’un groupe, valide la sélection puis enregistre le groupe. Quitter le formulaire sans enregistrer annule les changements.

Le sélecteur affiche les applications du lanceur et celles que Bzz connaît grâce aux réglages, aux notifications détectées ou à l’historique. Toute autre application utilise le groupe par défaut. Bzz utilise la vibration multimédia pour les tests et les alertes automatiques. Android peut limiter cet usage en arrière-plan selon le téléphone.

## Vérification sur téléphone

- Compare Double, Court-long et Court-très long. Teste ensuite une notification en mode sonnerie et en mode vibreur.
- Active le mode silencieux. Bzz ne doit demander aucune vibration automatique.
- Active Ne pas déranger. Compare une notification autorisée à une notification bloquée. Bzz vérifie le filtre Android. Le mode silencieux et les informations manquantes ont priorité. Android peut bloquer la vibration de Bzz même si la source bénéficie d’une exception.
- Compare un écran verrouillé et un écran déverrouillé. Le mode doux réduit la commande d’amplitude. Le ressenti dépend du moteur. Pour une amplitude par défaut, le calcul utilise le maximum comme référence car la valeur du système est inconnue.
- Envoie deux alertes de la même application en moins d’une seconde. Puis compare deux applications du même groupe et deux groupes différents pendant un motif long.
- Vérifie les alertes silencieuses. Bzz se base sur l’importance indiquée par Android et les règles de regroupement et de mise à jour. Certaines applications peuvent publier des alertes silencieuses sans signal distinct.
- Exporte les réglages. Modifie un groupe puis importe le fichier. Vérifie que le groupe retrouve son motif.

## Données

L’accès aux notifications est étendu. Bzz ne sauvegarde ni les titres ni le contenu des notifications. L’historique local contient au plus 50 événements avec l’heure, l’identifiant de l’application, le résultat et éventuellement l’identifiant du motif. Sa désactivation efface les événements. Bzz ne demande pas la permission Internet. Le fichier JSON contient les associations d’applications et les réglages. Il ne contient pas l’historique. Choisis un emplacement local pour conserver le fichier sur le téléphone.

## Compilation

Utilise le JDK 21 ou une version plus récente pour les tests Robolectric. Installe le SDK Android 37.1 et Build Tools 36.0.0. Configure le SDK dans Android Studio. Lance les commandes suivantes à la racine du projet.

    ./gradlew testDebugUnitTest lintDebug
    ./gradlew assembleDebug bundleRelease

Les tests Robolectric produisent des captures dans build/screens. Ils ne mesurent pas les vibrations physiques.

L’APK debug est signé pour les essais. Le fichier AAB de production doit être signé avec une clé d’envoi avant publication. Vérifie la disponibilité de l’identifiant app.bzz avant la première publication. Le projet ne contient aucune clé de publication.

## Licence

GNU GPL version 3. Le texte intégral figure dans LICENSE.
