# Téléphone

Appli Téléphone pour Android, libre et sans compte : appels, contacts, antispam, enregistreur et assistant au même endroit. Créée par [joynix28](https://github.com/joynix28).

*[English below](#english)*

![Appel entrant, clavier, appels, contacts et appel en cours](docs/ecrans.jpg)

*Captures de l'appli sur l'émulateur Android. Les noms et les numéros sont inventés.*

## Ce qu'elle fait

- **Appels** : liste et clavier sur le même écran. Tirez le clavier vers le haut pour l'avoir en grand. Recherche par lettres, noms et entreprises, double SIM, double appel, conférence, Bluetooth.
- **Quand ça sonne** : glissez pour répondre. Trois petits boutons pour refuser, envoyer un message ou être rappelé dans 10 minutes, une heure ou la durée de votre choix. La photo du contact remplit l'écran.
- **Pendant l'appel** : petite fenêtre ou bulle par-dessus les autres applis, barre verte pour revenir en un geste, note affichée au prochain appel.
- **Contacts** : photos, ajout rapide depuis un appel, import des contacts de tous les comptes Google du téléphone, export de tout en `.vcf`.
- **Mode mort** : refuse tous les appels sans un bruit, pour la durée voulue, avec ou sans SMS. Favoris ou contacts peuvent passer ; les urgences passent toujours.
- **Personnaliser** : huit styles, votre couleur, verre, polices, formes, clavier, écran d'appel, icône de l'appli. Quinze widgets.
- **Protection** : préfixes de démarchage de l'Arcep, listes publiques à activer ou à couper une par une, règles, heures calmes, signalement au 33700. Chaque filtrage explique sa raison. Fonctionne aussi à côté de Saracroche.
- **Sonneries** : par contact, par catégorie et par SIM, volume qui monte doucement, vibrations au choix.
- **Verre liquide** : une vraie lentille qui déforme et sépare les couleurs sur les bords (Android 13 et plus récent), un flou sur Android 12. Quatre niveaux, dont « aucun ».
- **Résumé d'appel par IA** : sur un appel enregistré, avec votre propre clé Gemini, Groq ou Cloudflare. Rien ne passe par un serveur de l'appli.
- **Assistant qui décroche** (expérimental) : il dit qu'il est une machine, demande la raison de l'appel et écrit tout en direct. Vous pouvez écouter et prendre l'appel à tout moment.
- **Réglages** : recherche, thème, couleurs, taille du texte et des touches, sauvegarde, page de tests, 7 langues (français, anglais, espagnol, allemand, italien, portugais, arabe).

### Avec ou sans Shizuku

| | Sans | Avec [Shizuku](https://shizuku.rikka.app) |
|---|---|---|
| Appels, contacts, protection, sonneries, widgets | oui | oui |
| Enregistrement | par le micro, haut-parleur conseillé | les deux voix, Android 12 et plus récent |
| Appels Wi-Fi | ouvre le réglage d'Android | se règle dans l'appli, même si la marque l'a caché |
| Assistant qui décroche | non, il envoie sa question par SMS | oui, si le téléphone le permet |

Android 10 ou plus récent.

## Installer

1. Téléchargez l'APK depuis la page [Releases](../../releases) et ouvrez-le.
2. L'appli vous guide : application Téléphone par défaut, autorisations, réglages du constructeur.
3. Un réglage est grisé ? **Infos de l'appli → menu en haut à droite → Autoriser les paramètres restreints**.

Sur Xiaomi, Redmi et Poco, activez aussi *Démarrage automatique*, *Afficher sur l'écran verrouillé* et *Afficher des fenêtres contextuelles en arrière-plan*. La page **Plus → Vérifier l'installation** y mène directement.

Avant de l'utiliser au quotidien, faites un appel entrant et un appel sortant de test, téléphone verrouillé compris. Gardez l'appli Téléphone d'origine installée.

L'appli porte le même nom que celle de Google. L'icône les distingue.

## Enregistrer ou faire résumer un appel

Prévenir l'autre personne est de votre responsabilité. En France, enregistrer des paroles privées sans consentement est un délit (article 226-1 du code pénal). L'appli le rappelle avant le premier enregistrement et avant le premier envoi à un service d'IA.

## Compiler

```sh
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

JDK 21. À chaque envoi de code sur la branche `joynix-phone`, GitHub compile l'APK, l'installe sur un émulateur, y simule des appels et publie le résultat dans Releases. Une nouvelle valeur de `versionName` crée une nouvelle version.

Android n'accepte une mise à jour que si elle est signée avec la même clé. Sans réglage, une clé est créée au premier passage et gardée dans le cache de GitHub, qui peut l'oublier. Pour une clé durable, créez-la une fois puis ajoutez quatre secrets dans *Settings → Secrets and variables → Actions* :

```sh
keytool -genkeypair -keystore joynix.jks -storetype PKCS12 -alias joynix -keyalg RSA -keysize 3072 -validity 20000
base64 -w0 joynix.jks
```

`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Gardez une copie du fichier `joynix.jks` hors du dépôt.

Pour modifier le code avec un assistant, lisez [AGENTS.md](AGENTS.md) et les fiches de [.claude/skills](.claude/skills).

## Licence

[GPL-3.0 ou ultérieure](LICENSE). Vous pouvez utiliser, modifier et partager ce projet. Toute copie, tout fork et toute version modifiée doit :

- rester open source sous la même licence ;
- **garder la mention de joynix28** dans le fichier [NOTICE](NOTICE), le README et la page À propos (section 7(b) de la GPL).

Merci aussi de [prévenir joynix28](../../issues/new) si vous créez un fork. C'est une demande, pas une condition : la GPL ne permet pas de l'imposer.

## Crédits

Code repris : Joynix Androcord (enregistreur, GPL-3.0-or-later) et Material Symbols (icônes, Apache-2.0). Le modèle optique du verre suit [Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android) et [liquid-glass](https://github.com/nikdelvin/liquid-glass) (MIT). Données : [numeros-fr](https://github.com/pdg-yns/numeros-fr) d'après l'Arcep, [SpamCallerBlocklist](https://github.com/foureight84/SpamCallerBlocklist), [PhoneBlock](https://phoneblock.net).

Idées, sans code copié : [One Dialer](https://github.com/syedarhamraza/one-dialer), [NeonDialer](https://github.com/saeedBzdev/NeonDialer), [Dial](https://github.com/Hk-178/dial), [Diller](https://github.com/technicalnihilist-lgtm/diller), [RPhone](https://github.com/Goodwy/RPhone), [NovaDial](https://github.com/dhilipmpms/NovaDial), [Fossify Phone](https://github.com/FossifyOrg/Phone), [Saracroche](https://codeberg.org/cbouvat/saracroche-android). Détails dans [NOTICE](NOTICE).

Ce projet n'est lié ni à Xiaomi, ni à Google, ni à Apple, ni à Orange.

---

## English

**Phone** is a free phone app for Android, without any account: calls, contacts, spam filter, recorder and assistant in one place. Created by [joynix28](https://github.com/joynix28).

- **Calls**: list and keypad on one screen, pull the keypad up to use the whole screen. Search by letters, names and companies, dual SIM, call waiting, conference, picture-in-picture or bubble.
- **When it rings**: slide to answer. Small buttons to decline, send a message, or be reminded after the delay you choose. The contact's photo fills the screen.
- **Contacts**: photos, quick saving from a call, import from every Google account on the phone, export of everything as `.vcf`.
- **Dead mode**: refuses every call without a sound, for as long as you want, with or without a text message. Favourites or contacts may get through; emergency services always do.
- **Personalise**: eight styles, your own colour, glass, typefaces, shapes, keypad, call screen, app icon. Fifteen widgets.
- **Protection**: French cold-call ranges, public lists you switch on or off one by one, personal rules, quiet hours. Every filtered call says why.
- **Ringtones** by contact, category and SIM, rising volume, vibration patterns.
- **Liquid glass**: a real lens with bent and split edges on Android 13 and later, blur on Android 12, four levels including none.
- **AI call summary** of a recorded call, with your own Gemini, Groq or Cloudflare key. No server of ours in between.
- **Assistant that answers** (experimental): says it is a machine, asks why people call, writes it down live. Listen or take over at any time. Needs Shizuku and a phone that allows it.
- **Recording** of both sides through Shizuku or wireless debugging, without root; microphone otherwise. Check the law where you live and tell the other person.
- Seven languages, dark theme, text zoom, tablets, widgets, quick settings tiles, backup, a page that tests the phone.

Download the APK from [Releases](../../releases) and follow the first-launch steps. Android 10 or later. Build with JDK 21: `./gradlew :app:assembleRelease`.

**Licence**: GPL-3.0-or-later. Copies, forks and modified versions must stay open source and keep the credit to joynix28 in [NOTICE](NOTICE), the README and the About page. Please also [tell joynix28](../../issues/new) about your fork; this is a request, not a condition.
