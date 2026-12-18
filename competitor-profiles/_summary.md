# Bzz et les vibrations par application sur Android

18 décembre 2026 · Analyse rapide de huit solutions pour préparer la fiche Google Play.

## Synthèse

Alarmcon présente la promesse la plus proche. BuzzKill montre que les vibrations personnalisées et le fonctionnement hors ligne existent aussi dans un gestionnaire de notifications plus général. Pour Bzz, la piste la plus utile à tester est de montrer comment reconnaître plusieurs applications avec seulement deux rythmes. Cette piste part du [besoin du créateur](../.agents/product-marketing.md). Sa valeur pour les testeurs reste à confirmer.

## Comparaison des offres

Chaque profil contient la source publique et un relevé daté. Les prix dépendent du pays affiché par Google Play. Aucun tarif français confirmé.

| Profil | Angle annoncé, reformulé | Modèle ou prix affiché |
| --- | --- | --- |
| Bzz | Reconnaître une application ou un groupe au toucher | Gratuit et open source |
| [Alarmcon: Vibe Patterns](alarmcon.md) | Reconnaître une notification au toucher | 1,49 $ |
| [BuzzKill Notification Manager](buzzkill.md) | Automatiser le traitement des notifications | 399 ¥ |
| [Notifier](notifier.md) | Associer un motif à une application Android | Tarif non établi |
| [NotifyTone Notification Sounds](notifytone.md) | Identifier l’application grâce au son | 3 règles sonores au départ, achat Premium unique |
| [Tilin: Flash Alerts per App](tilin.md) | Identifier une application grâce au flash, au son ou à la vibration | Achat Premium unique |
| [re Message Tone & Buzz](re-buzz.md) | Déclencher une vibration selon le texte du message | Publicités et achats intégrés |
| [Oh My Buzz](oh-my-buzz.md) | Faire remarquer une alerte manquée | Publicités indiquées |
| [Feel The Wear 2 Notifications](feel-the-wear.md) | Distinguer les alertes au poignet | 4,49 $ |

## Carte de positionnement

Classement qualitatif selon le signal et la règle mis en avant. Une application peut couvrir plusieurs cases.

| Signal principal | Application ou groupe | Règles plus fines sur le message |
| --- | --- | --- |
| Vibration du téléphone | Bzz, Notifier, Oh My Buzz pour les rappels | Alarmcon |
| Son, lumière ou combinaison de signaux | NotifyTone, Tilin | BuzzKill, re Message Tone & Buzz |
| Vibration au poignet | Feel The Wear 2 | Hors périmètre |

## Ce que la comparaison change pour la fiche

1. **Commencer par la situation.** Alarmcon et Tilin abordent déjà la reconnaissance sans écran. Expliquer le geste avec deux exemples concrets.
2. **Montrer le groupe.** Deux messageries peuvent partager « Double ». L’application de courrier utilise « Court-long ». Les deux rythmes figurent dans [les motifs de Bzz](../src/main/java/app/bzz/Model.kt). Pour identifier chaque appli séparément, créer un groupe par appli.
3. **Rendre le prix concret.** NotifyTone associe les motifs personnalisés à Premium. Montrer la création d’un rythme dans Bzz et préciser que cette fonction est incluse gratuitement. Garder les noms des concurrents hors de la fiche.
4. **Expliquer la confidentialité.** BuzzKill annonce aussi un fonctionnement sans Internet. Expliquer pourquoi Bzz demande l’accès aux notifications et ce que garde l’historique local. Éviter les promesses absolues sur les données.
5. **Écarter une confusion.** Alarmcon et BuzzKill annoncent des règles par expéditeur ou contact. Bzz ne permet pas de reconnaître deux personnes qui écrivent dans la même application.

## Proposition à tester

> À chaque appli sa vibration. Ton téléphone reste dans ta poche.

Première capture proposée : montrer deux rythmes visibles et leurs usages. Deux impulsions courtes pour les messages. Une courte puis une longue pour les e-mails. La première capture actuelle montre surtout le motif par défaut et les messages. Le rythme des e-mails doit être visible pour cette démonstration.

Tester ensuite le regroupement. Donner aux testeurs deux applications de messagerie et une de courrier. Leur demander quels signaux ils veulent distinguer, puis vérifier s’ils reconnaissent la bonne catégorie sans regarder l’écran. Ne pas présenter ce résultat comme acquis.

## Méthode et limites

Recherche en français et en anglais sur Google Play et GitHub autour des vibrations personnalisées par application. Sélection de six offres qui recoupent la fonction principale et de deux alternatives pour les rappels ou les montres. Les outils de vibration manuelle et les applications limitées aux appels sont exclus.

Les fonctions et les tarifs viennent des pages consultées. Une fonction non mentionnée reste à vérifier. Pas de test sur appareil, d’analyse systématique des avis ni de mesure des recherches, du trafic ou des liens entrants. Les réglages propres aux fabricants varient et ne sont pas évalués ici.
