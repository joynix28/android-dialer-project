<h1 align="center">Yet Another Dialer</h1>
<p align="center"><b>(YAD, Téléphone)</b></p>

<p align="center"><b>L'appli d'appels Android tout-en-un, libre et gratuite.</b><br>
Appels, enregistrement, résumé par IA, antispam et verre liquide. Sans compte, sans pub.</p>

<p align="center">
  <a href="https://github.com/joynix28/yet-another-dialer/releases/latest"><img alt="Version" src="https://img.shields.io/github/v/release/joynix28/yet-another-dialer?label=version&color=16A34A"></a>
  <a href="https://github.com/joynix28/yet-another-dialer/actions"><img alt="Build" src="https://img.shields.io/github/check-runs/joynix28/yet-another-dialer/main?nameFilter=apk&label=build"></a>
  <a href="https://github.com/joynix28/yet-another-dialer/releases"><img alt="téléchargements" src="https://img.shields.io/github/downloads/joynix28/yet-another-dialer/total?label=t%C3%A9l%C3%A9chargements&color=0C8F9E"></a>
  <a href="https://hits.sh/github.com/joynix28/yet-another-dialer/"><img alt="vues" src="https://hits.sh/github.com/joynix28/yet-another-dialer.svg?label=vues&color=8A44D6"></a>
  <a href="https://github.com/joynix28/yet-another-dialer/stargazers"><img alt="étoiles" src="https://img.shields.io/github/stars/joynix28/yet-another-dialer?label=%C3%A9toiles&color=E08A00"></a>
  <img alt="Android 9+" src="https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white">
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/GPL--3.0-or--later-3A66F0"></a>
</p>

<p align="center">
  <a href="https://github.com/joynix28/yet-another-dialer/releases/latest"><b>⬇️ Télécharger l'APK</b></a> ·
  <a href="CHANGELOG.md">Nouveautés</a> ·
  <a href="https://github.com/joynix28/yet-another-dialer/issues">Signaler un bug</a> ·
  <a href="README.en.md">🇬🇧 English</a>
</p>

![L'appli Téléphone](docs/ecrans.jpg)

<p align="center"><sub>Captures prises sur un téléphone simulé. Les noms, les numéros et le résumé sont inventés.</sub></p>

## Ce qu'elle fait

- 📞 **Appels** : clavier intelligent, double SIM, conférence, rappels, messages rapides, bulle
- 👥 **Contacts** : Google, téléphone et SIM réunis, doublons fusionnés, import et export `.vcf`
- 🎙️ **Enregistrement d'appels** : les deux voix *(via Shizuku)*, ou le micro sans lui
- ✨ **Résumé des conversations par IA** : l'essentiel, les choses à faire, les dates *(votre clé API ; Shizuku pour entendre les deux voix)*
- 🤖 **Réponse par IA si vous êtes indisponible** : un assistant décroche et note tout, expérimental *(Shizuku + clé API)*
- ⌨️ **Parler en texte** : vous écrivez, une voix le dit dans l'appel, sans votre micro ; transcription avec ou sans IA *(Shizuku)*
- ☎️ **Mode standard** : l'appel est pris à votre place, avec votre accueil et une musique, puis le téléphone sonne ; répondeur, horaires, filtres, plusieurs musiques, messages répétés, touches au choix *(Shizuku)*
- ⏸️ **Mise en attente** : pendant un appel, la personne entend votre musique, un fichier ou votre voix *(Shizuku)*
- 🎭 **Voix modifiée pendant l'appel** : 15 voix *(Shizuku)*
- 🛡️ **Antispam** : démarchage français reconnu d'office, listes publiques, vos propres règles
- 🔕 **Mode silencieux** (« Mode hors ligne » dans l'appli) : refuse tous les appels pendant la durée choisie, sauf vos favoris si vous voulez. Les urgences passent toujours
- 💧 **Verre liquide**, dans l'esprit du Liquid Glass d'Apple : quatre intensités, dont aucune
- 🎨 **Personnalisation poussée** : styles, couleurs, polices, clavier, écran d'appel, icône de l'appli (1 400 symboles, emojis ou votre image, toutes les couleurs)
- 🧩 **18 widgets**, dont un clavier entier sur l'écran d'accueil
- 🌍 **Multilingue** : français, anglais, espagnol, allemand, italien, portugais, arabe
- ✈️ **100 % sans Internet si vous voulez** : un interrupteur, et l'appli ne parle plus à personne
- 📜 **Logs en direct** : tout ce que fait l'appli, à filtrer, copier ou partager, sans aucun nom, numéro ni message
- 🔓 **Open source** (GPL-3.0) et **gratuit** : pas de compte, pas de pub, pas de suivi

Tout marche **en Wi-Fi comme en 4G/5G**. La **clé API** se crée chez le service de votre choix (Gemini, Groq, Mistral, Cloudflare) et se colle dans l'appli. **[Shizuku](https://shizuku.rikka.app)** est une appli gratuite, sans root ; sur un téléphone rooté, le root peut la remplacer. Les deux sont facultatifs : sans eux, tout le reste marche.

## L'installer

1. [Téléchargez l'APK](https://github.com/joynix28/yet-another-dialer/releases/latest) et ouvrez-le.
2. Suivez l'accueil : appli par défaut, autorisations, réglages de votre marque.
3. Avec Shizuku, un bouton accorde tout le reste.

Un réglage est grisé ? **Infos de l'appli → menu en haut à droite → Autoriser les paramètres restreints.** Faites ensuite un appel de test dans chaque sens, et gardez l'appli d'origine installée.

**Deux versions** : [la normale](https://github.com/joynix28/yet-another-dialer/releases/latest) et [la bêta](https://github.com/joynix28/yet-another-dialer/releases), qui reçoit les nouveautés en premier et s'installe à côté.

## Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 18 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral ou Cloudflare) |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou la liaison ADB intégrée |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard et répondeur (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

> **Enregistrer un appel** : prévenez l'autre personne. En France, enregistrer des paroles privées sans consentement est un délit (article 226-1 du code pénal).
>
> **Voix modifiée** : pour s'amuser ou protéger sa vie privée, jamais pour tromper. Indisponible pour les urgences.

## Vos données

- Contacts, journal, notes et enregistrements restent sur le téléphone. Aucun serveur à nous.
- Un appel ne part vers une IA que si vous avez mis votre clé et accepté.
- La voix est modifiée sur le téléphone, rien n'est envoyé.
- **« Ne pas utiliser Internet »** (premier lancement ou réglages) : l'appli n'envoie et ne reçoit plus rien. Réversible à tout moment.
- Pour les mises à jour, l'appli lit chaque jour la liste des versions sur GitHub, sans rien dire de vous. Cela se coupe dans les réglages.

<details>
<summary><b>Comparaison avec d'autres applis</b></summary>

| | **Téléphone** | Téléphone de Google | Fossify Phone | Rill Phone | One Dialer |
|---|---|---|---|---|---|
| Open source | ✅ GPL-3.0 | ❌ | ✅ GPL-3.0 | ✅ GPL-3.0 | ✅ GPL-3.0 |
| Enregistrement | ✅ deux voix avec Shizuku, micro sinon | ⚠️ selon pays et téléphone, l'autre est prévenu par une annonce | ❌ | ❌ | ⚠️ avec une deuxième appli |
| Résumé par IA | ✅ avec ta clé, dès Android 9 | ⚠️ Pixel 9 et plus récents, certains pays | ❌ | ❌ | ❌ |
| Assistant qui répond | 🧪 expérimental, avec Shizuku | ⚠️ Pixel surtout ; manuel en France | ❌ | ❌ | ❌ |
| Démarchage français reconnu (Arcep) | ✅ | non documenté | ❌ | ❌ | ❌ |
| Tout refuser avec durée et SMS | ✅ | non documenté | ❌ | ❌ | ❌ |
| Widgets | ✅ 18 | non comparé | ❌ | 1 | ❌ |
| Verre liquide | ✅ | ❌ | ❌ | ✅ | ✅ |
| Fonctionne sans accès à Internet | ⚠️ oui, sauf listes et IA | non documenté | ✅ aucune permission Internet | ⚠️ | ⚠️ |
| Langues | 7 | des dizaines | environ 80 | environ 18 | 8 |
| Où la trouver | GitHub | Google Play | F-Droid, Google Play | Google Play, GitHub | Google Play (test ouvert), GitHub |

<sub>Vérifié fin décembre 2026 dans le code et la documentation publics de chaque projet ([aide Google : enregistrement](https://support.google.com/phoneapp/answer/9803950), [filtrage](https://support.google.com/phoneapp/answer/9118387), [Fossify Phone](https://github.com/FossifyOrg/Phone), [Rill Phone](https://github.com/Goodwy/RPhone), [One Dialer](https://github.com/syedarhamraza/one-dialer)). Une erreur ? [Dis-le](../../issues/new), elle sera corrigée.</sub>

Téléphone est jeune. Pour une appli éprouvée depuis des années et qui ne touche jamais à Internet, Fossify Phone est excellente.

</details>

## Participer

Une idée, un bug, une traduction ? [Ouvrez un ticket](../../issues/new). Pour compiler ou publier votre version : [docs/COMPILER.md](docs/COMPILER.md).

<a id="credits"></a>
## Crédits

**Code repris**

- **[VoiceMaude](https://github.com/joynix28/VoiceMaude)** — par Joy (joynix28), d'après [Voracle](https://github.com/fox3000foxy/Voracle) par Foxy (fox3000foxy) : la voix modifiée. Le moteur suit [Beatrice 2](https://github.com/ichigirl/beatrice-v2-kotlin-port) (Project Beatrice, IchiGirl).
- **[Joynix Androcord](https://github.com/joynix28/joynix-androcord)** : le moteur d'enregistrement.
- **[Phosphor Icons](https://github.com/phosphor-icons/core)** : les icônes.

**Données** : [numeros-fr](https://github.com/pdg-yns/numeros-fr) d'après l'Arcep, [SpamCallerBlocklist](https://github.com/foureight84/SpamCallerBlocklist), [PhoneBlock](https://phoneblock.net).

**Idées, sans code copié** : [Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android), [liquid-glass](https://github.com/nikdelvin/liquid-glass), [PrismalAGSL](https://github.com/styropyr0/PrismalAGSL), [One Dialer](https://github.com/syedarhamraza/one-dialer), [NeonDialer](https://github.com/saeedBzdev/NeonDialer), [Dial](https://github.com/Hk-178/dial), [Diller](https://github.com/technicalnihilist-lgtm/diller), [Rill Phone](https://github.com/Goodwy/RPhone), [NovaDial](https://github.com/dhilipmpms/NovaDial), [Fossify Phone](https://github.com/FossifyOrg/Phone), [Saracroche](https://codeberg.org/cbouvat/saracroche-android).

Tout est détaillé dans [NOTICE](NOTICE). Projet sans lien avec Google, Xiaomi, Apple ou Orange.

## Licence et utilisation de l'IA

**Licence.** [GPL-3.0 ou ultérieure](LICENSE). Vous pouvez utiliser, modifier et partager. Toute copie, tout fork et toute version modifiée doit rester open source sous la même licence et **garder la mention de [joynix28](https://github.com/joynix28)** dans [NOTICE](NOTICE), le README et la page À propos (section 7(b) de la GPL). Merci aussi de [me prévenir](../../issues/new) si vous faites un fork : c'est une demande, la GPL ne permet pas de l'imposer.

**IA.** J'assume : cette appli est écrite avec l'aide d'une IA (Claude, d'Anthropic). Je décide de ce qu'elle fait, je l'essaie sur mon téléphone et je réponds de ce que je publie. À chaque version, le code passe des tests unitaires et une analyse automatique, puis l'APK est installé sur un téléphone simulé qui reçoit des appels simulés. Tout est public : le code, les tests et leurs résultats.
