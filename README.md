# Joynix Phone

Appli Téléphone pour Android, libre et sans compte : appels, contacts, antispam et enregistreur au même endroit. Créée par [joynix28](https://github.com/joynix28).

*[English below](#english)*

![Maquette des écrans principaux](docs/maquette.png)

*Maquette de l'interface, pas des captures de l'appli.*

## Ce qu'elle fait

- **Appels** : liste avec clavier ancré, recherche par lettres (T9), double SIM, double appel, conférence, Bluetooth, clavier pendant l'appel, réponses rapides, rappel plus tard, note affichée au prochain appel.
- **Écran d'appel** : plein écran même téléphone verrouillé, puis petite fenêtre (PiP) ou bulle par-dessus les autres applis. Chaque contact a sa couleur, partout.
- **Contacts et favoris** : fiche complète, historique et durées, actions WhatsApp, Signal ou Telegram, numérotation rapide, widgets et raccourcis.
- **Protection** : préfixes de démarchage publiés par l'Arcep, numéros masqués, étrangers ou usurpés, règles personnelles, listes importées, heures calmes, signalement au 33700. Tout se décide sur le téléphone.
- **Enregistrement** : moteur de [Joynix Androcord](https://github.com/joynix28/joynix-androcord) avec Shizuku ou le débogage sans fil, sans root. Repli sur le micro grâce à un réglage d'accessibilité.
- **Réglages** : thème, couleurs, taille du texte, taille du clavier, second alphabet, 7 langues (français, anglais, espagnol, allemand, italien, portugais, arabe), sauvegarde.

Android 10 ou plus récent. L'enregistrement des deux voix demande Android 12.

## Installer

1. Téléchargez `joynix-phone.apk` depuis la page [Releases](../../releases) et ouvrez-le.
2. L'appli vous guide : application Téléphone par défaut, autorisations, réglages du constructeur.
3. Un réglage est grisé ? **Infos de l'appli → menu en haut à droite → Autoriser les paramètres restreints**.

Sur Xiaomi, Redmi et Poco, activez aussi *Démarrage automatique*, *Afficher sur l'écran verrouillé* et *Afficher des fenêtres contextuelles en arrière-plan*. La page **Plus → Vérifier l'installation** y mène directement.

Avant de l'utiliser au quotidien, faites un appel entrant et un appel sortant de test, téléphone verrouillé compris. Gardez l'appli Téléphone d'origine installée.

## Enregistrer un appel

Prévenir l'autre personne est de votre responsabilité. En France, enregistrer des paroles privées sans consentement est un délit (article 226-1 du code pénal). L'appli le rappelle avant le premier enregistrement.

## Compiler

```sh
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

JDK 21. À chaque envoi de code, GitHub compile l'APK et le publie dans Releases.

Android n'accepte une mise à jour que si elle est signée avec la même clé. Sans réglage, une clé est créée au premier passage et gardée dans le cache de GitHub, qui peut l'oublier. Pour une clé durable, créez-la une fois puis ajoutez quatre secrets dans *Settings → Secrets and variables → Actions* :

```sh
keytool -genkeypair -keystore joynix.jks -storetype PKCS12 -alias joynix -keyalg RSA -keysize 3072 -validity 20000
base64 -w0 joynix.jks
```

`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Gardez une copie du fichier `joynix.jks` hors du dépôt.

## Licence

[GPL-3.0 ou ultérieure](LICENSE). Vous pouvez utiliser, modifier et partager ce projet. Toute copie, tout fork et toute version modifiée doit :

- rester open source sous la même licence ;
- **garder la mention de joynix28** dans le fichier [NOTICE](NOTICE), le README et la page À propos (section 7(b) de la GPL).

Merci aussi de [prévenir joynix28](../../issues/new) si vous créez un fork. C'est une demande, pas une condition : la GPL ne permet pas de l'imposer. Un petit workflow GitHub ouvre de toute façon un message quand quelqu'un fait un fork public.

## Credits

Code repris : Joynix Androcord (enregistreur, GPL-3.0-or-later) et Material Symbols (icônes, Apache-2.0). Idées, sans code copié : [One Dialer](https://github.com/syedarhamraza/one-dialer), [NeonDialer](https://github.com/saeedBzdev/NeonDialer), [Dial](https://github.com/Hk-178/dial), [Diller](https://github.com/technicalnihilist-lgtm/diller), [RPhone](https://github.com/Goodwy/RPhone), [Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android), [NovaDial](https://github.com/dhilipmpms/NovaDial), [Fossify Phone](https://github.com/FossifyOrg/Phone), [Saracroche](https://codeberg.org/cbouvat/saracroche-android). Détails dans [NOTICE](NOTICE).

Joynix Phone n'est lié ni à Xiaomi, ni à Google, ni à Orange.

---

## English

A free phone app for Android, without any account: calls, contacts, spam filter and recorder in one place. Created by [joynix28](https://github.com/joynix28).

- **Calls**: call list with a docked keypad, T9 search, dual SIM, call waiting, conference, quick replies, reminders, notes shown on the next call, picture-in-picture or bubble.
- **Protection**: regulator number ranges (France), hidden, foreign or faked numbers, personal rules, imported lists, quiet hours. Decided on the phone; nothing is sent.
- **Recording**: the engine of [Joynix Androcord](https://github.com/joynix28/joynix-androcord) through Shizuku or wireless debugging, without root. Check the law where you live and tell the other person.
- Seven languages, dark theme, text zoom, tablets, widgets, quick settings tiles, backup.

Download `joynix-phone.apk` from [Releases](../../releases) and follow the first-launch steps. Android 10 or later. Build with JDK 21: `./gradlew :app:assembleRelease`.

**Licence**: GPL-3.0-or-later. Copies, forks and modified versions must stay open source and keep the credit to joynix28 in [NOTICE](NOTICE), the README and the About page. Please also [tell joynix28](../../issues/new) about your fork; this is a request, not a condition.
