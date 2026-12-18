# Product Marketing Context

**Document version:** v2  
**Last updated:** 2026-12-18

Le créateur de Bzz a confirmé le problème de départ et le modèle économique. Les fonctions décrites viennent du dépôt. Les motivations et les objections des autres utilisateurs restent à vérifier.

## Product Overview

**Promesse proposée en français**

> Reconnais l’appli qui te notifie sans sortir ton téléphone de ta poche.

**Promesse anglaise du README**

> Tell notifications apart without taking your phone out of your pocket.

Deux vibrations courtes pour les messages. Une courte puis une longue pour les e-mails. Avec Bzz, tu choisis un rythme pour chaque groupe d’applications. Tu peux aussi créer un groupe pour une seule application.

- **Catégorie proposée** — Personnalisation sur Google Play. Tester les recherches « vibration par application » et « custom notification vibrations ».
- **Produit** — Application Android 9 et versions ultérieures, en français et en anglais. Code ouvert sous licence GPL v3.
- **Modèle économique** — Bzz est gratuit et open source. Le créateur a confirmé ce choix.

## Target Audience

**Public prioritaire à vérifier** — Les personnes qui gardent souvent leur téléphone Android en mode vibreur et reçoivent des notifications de plusieurs applications. Elles choisissent et configurent elles-mêmes Bzz.

| Situation envisagée | Ce que la personne cherche à faire |
| --- | --- |
| En réunion, le téléphone reste dans la poche. | Distinguer une alerte de messagerie d’un e-mail pour décider si elle doit regarder l’écran. |
| Plusieurs applications servent aux échanges professionnels. | Leur donner un rythme commun, différent de celui des applications personnelles. |
| La personne utilise déjà son téléphone. | Réduire ou couper les vibrations d’un groupe quand le téléphone est déverrouillé. |

**Limite importante** — Si une seule application reçoit les messages personnels et professionnels, Bzz leur applique le même motif. La règle dépend de l’application qui émet la notification. Elle ne distingue ni les contacts ni les conversations.

## Problems & Pain Points

**Problème de départ, dans les mots du créateur de Bzz**

> Devoir sortir mon téléphone à chaque vibration pour savoir quelle appli m'envoie une notification.

Quand plusieurs applications produisent la même vibration, le téléphone signale une alerte sans en indiquer la source. Pour savoir si elle mérite son attention, la personne sort son téléphone et regarde l’écran.

Le coût supposé est une interruption répétée. La tension à vérifier est la crainte de manquer un message attendu si l’on coupe les alertes. Aucun gain de temps n’a été mesuré.

## Competitive Landscape

Première carte des solutions possibles. L’étude concurrentielle doit encore identifier les applications, vérifier leurs fonctions et comparer les limites selon les appareils.

| Type | Solution possible | Question à vérifier |
| --- | --- | --- |
| Direct | Applications Android de vibration personnalisée | Combien d’étapes faut-il pour créer, tester et partager un même rythme entre plusieurs applications ? |
| Secondaire | Réglages Android du téléphone ou de chaque application | Sur quels appareils peut-on choisir des rythmes distincts sans installer d’application ? |
| Indirect | Sons distincts, montre connectée ou consultation de l’écran | Dans quelles situations le son, un accessoire ou un regard sur l’écran conviennent-ils déjà ? |

## Differentiation

**Angle à tester** — Identifier l’application à l’origine d’une notification sans sortir son téléphone. Pour distinguer deux applications, attribuer à chacune un motif différent. Pour reconnaître un ensemble d’applications, les réunir dans un même groupe.

Présenter la gratuité et le code ouvert juste après cette démonstration.

1. Commencer par une différence facile à sentir. Comparer « Double » et « Court-long ».
2. Montrer comment plusieurs applications peuvent partager un rythme. Les autres gardent le motif par défaut.
3. Montrer comment taper son propre rythme, le tester puis ajuster les durées.
4. Expliquer l’accès aux notifications au moment où la personne doit décider si elle l’accorde.

Ces capacités sont vérifiées. Leur importance dans le choix de Bzz et leur éventuelle exclusivité restent à établir.

## Objections

Questions anticipées, sans témoignage utilisateur à ce stade.

| Question possible | Réponse à donner |
| --- | --- |
| Pourquoi donner accès aux notifications ? | Android donne un accès étendu. Bzz identifie l’application à l’origine de la notification. Il ne conserve ni le titre ni le contenu des messages et ne demande pas la permission Internet. L’historique local facultatif garde jusqu’à 50 événements, dont l’identifiant de l’application. Le désactiver efface cet historique. |
| Vais-je sentir deux vibrations ? | La vibration Android peut s’ajouter à celle de Bzz. Le guide explique comment régler séparément les vibrations des notifications et des médias. Ces réglages touchent toutes les applications. |
| Le mode doux fonctionnera-t-il sur mon téléphone ? | Il faut un appareil qui permet de régler l’intensité du vibreur. Sinon, le motif garde son intensité habituelle. |

**À qui Bzz convient peu** — Une personne qui veut reconnaître un expéditeur précis, recevoir des vibrations en mode silencieux ou éviter tout accès aux notifications. Bzz respecte les restrictions Android, dont le mode Ne pas déranger.

## Switching Dynamics

| Facteur à vérifier | Hypothèse |
| --- | --- |
| Déclencheur | Sortir son téléphone plusieurs fois pour des alertes qui pouvaient attendre. |
| Attrait | Sentir dès le premier essai la différence entre deux rythmes. |
| Habitude | Regarder l’écran à chaque vibration est déjà un réflexe. |
| Frein | Accorder un accès étendu et modifier des réglages Android avant de savoir si les motifs seront utiles. |

## Customer Language

La formulation du créateur figure dans la section « Problems & Pain Points ». Aucun témoignage de testeur recueilli. Les textes du README et de l’interface sont des sources produit. Recueillir les mots exacts des testeurs sur leur dernière interruption et sur la première vibration qu’ils ont reconnue.

| Terme | Usage |
| --- | --- |
| Vibration | Ce que la personne sent. Employer ce mot dans les titres et les recherches. |
| Rythme | La succession de vibrations et de pauses. Employer ce mot pour faire imaginer le geste. |
| Motif | Le rythme enregistré que la personne retrouve dans la bibliothèque. |
| Groupe | Une ou plusieurs applications associées au même motif. |

Éviter « reconnais qui t’écrit », qui suggère une détection par contact. Éviter « aucune donnée enregistrée », qui omet l’historique facultatif. Éviter « ne rate plus jamais une alerte », car Android peut bloquer une vibration.

## Brand Voice

Le README et l’interface servent de référence. Leur efficacité commerciale reste à mesurer. La proposition française reprend le tutoiement de l’application. La première ébauche de fiche utilisait le vouvoiement.

| Trait | À faire | À éviter | Extrait du produit |
| --- | --- | --- | --- |
| Concret | Décrire une sensation que l’on peut reproduire. | Les promesses abstraites. | « Essaie Double, deux vibrations courtes. » |
| Direct | Donner une action à la fois. | Les longues introductions. | « Capturer un rythme » |
| Transparent | Nommer les limites du téléphone. | Les garanties absolues. | « Ce téléphone gère uniquement le rythme. Le mode doux est indisponible. » |
| Calme | Donner une vérification simple en cas de problème. | Faire porter la faute à la personne. | « Vibration indisponible. Vérifie les réglages de vibration du téléphone. » |

**Fiche et lancement** — Ouvrir sur le téléphone dans la poche, puis faire sentir la différence avec deux exemples.

**Assistance et erreurs** — Nommer le réglage exact et préciser son effet avant de proposer de le modifier.

**Réseaux sociaux** — Montrer un essai court avec deux rythmes. Inviter la personne à choisir celui qu’elle reconnaît le mieux.

## Proof Points

| Affirmation vérifiable | Source dans le dépôt |
| --- | --- |
| 11 motifs prédéfinis, dont Double, Battement et Court-long | [Model.kt](../src/main/java/app/bzz/Model.kt) |
| Capture d’un rythme et réglage des impulsions | [Editor.kt](../src/main/java/app/bzz/Editor.kt) |
| Choix du groupe par application et prise en compte des règles Android | [Model.kt](../src/main/java/app/bzz/Model.kt) et [Listener.kt](../src/main/java/app/bzz/Listener.kt) |
| Accès aux notifications, absence de permission Internet et historique local | [AndroidManifest.xml](../src/main/AndroidManifest.xml), [README](../README.md) et [Preferences.kt](../src/main/java/app/bzz/Preferences.kt) |

Aucun chiffre d’adoption, témoignage ou résultat utilisateur vérifié à publier.

## Goals

- **Objectif proposé pour le test interne** — Vérifier si une personne reconnaît le bon groupe sans regarder l’écran après avoir configuré deux motifs.
- **Action sur la fiche** — Installer Bzz depuis Google Play.
- **Première réussite** — Configurer deux groupes, verrouiller le téléphone, recevoir une vraie notification et identifier son groupe avant de regarder l’écran.
- **Mesure proposée** — Demander aux testeurs quels rythmes ils ont choisis, ce qu’ils ont reconnu et où ils ont hésité. Recueillir les réponses directement. Aucun résultat disponible.

## Learnings

| Date | Learning | Evidence | Applies to | Status |
| --- | --- | --- | --- | --- |

## Changelog

- v2 (2026-12-18) — Précision de la promesse à partir du besoin exprimé par le créateur. Confirmation du modèle gratuit et open source.
- v1 (2026-12-18) — Initial context.
