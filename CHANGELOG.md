# Versions

## 1.14.6

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Protector : plus de risque d'être entendu en double.** Beaucoup de téléphones rendent l'appel parfaitement silencieux entre les mots. Téléphone ne prend plus ce silence pour la preuve que votre vrai micro est retiré : il attend quelques mots. Essayé sur 2 688 débuts d'appel simulés avec des voix réelles : aucune erreur.
- Le micro gardé pour la traduction d'appels n'est plus écarté parce que personne ne parlait pendant que ça sonnait.
- Le rapport dit à quel niveau chaque micro a été entendu.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Protector: no more risk of being heard twice.** Many phones make a call perfectly silent between the words. Phone no longer takes that silence for the proof that your real microphone is off: it waits for a few words. Tried on 2,688 simulated beginnings of a call with real voices: no mistake.
- The microphone kept for call translation is no longer left out because nobody spoke while it rang.
- The report says how loud each microphone was heard.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.14.5

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Votre voix reste entière au haut-parleur** quand Téléphone parle à votre place dans l'appel (Protector, voix modifiée). Les téléphones enlèvent déjà l'écho eux-mêmes : Téléphone le voit maintenant et n'enlève plus rien de plus. Mesuré sur des voix réelles : de 7 à 16 % de mots rognés avant, moins de 1 % maintenant.
- À l'oreille aussi, les mots dits juste après l'autre personne passent en entier.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Your voice stays whole on the loudspeaker** when Phone speaks in your place in the call (Protector, changed voice). Phones already take the echo away by themselves: Phone now sees it and removes nothing more. Measured on real voices: from 7 to 16% of the words clipped before, less than 1% now.
- At the ear too, words said right after the other person go through whole.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.14.4

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Protector sur les Xiaomi récents** : pendant que ça sonne chez l'autre, Téléphone cherche quel micro lui reste quand celui de l'appel est coupé, et prend exactement celui-là. L'autre personne n'attend pas.
- Si un micro trouvé ne répond plus, votre vrai micro revient en une seconde, sans chercher plus loin.
- Comme en 1.14.3, votre vrai micro reste en place tant que le remplacement n'est pas vérifié.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Protector on recent Xiaomi phones**: while it rings at the other end, Phone looks for the microphone it still has once the one of the call is muted, and uses exactly that one. The other person does not wait.
- If a microphone that was found no longer answers, your real one is back within a second, without looking further.
- As in 1.14.3, your real microphone stays in place until the replacement is checked.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.14.3

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Protector : on vous entend dans vos appels.** Sur les Xiaomi récents, couper le micro d'un appel le coupe aussi pour toutes les applis : Téléphone cherchait votre voix pendant quelques secondes de silence, puis abandonnait. Il passe maintenant par un autre interrupteur, qui ne touche que l'appel.
- **Votre vrai micro reste en place tant que le remplacement n'est pas vérifié.** Si le téléphone ne le permet pas, l'appel se passe normalement, sans blanc.
- La touche « Muet » reste la vôtre pendant cette vérification.
- Au haut-parleur, l'écho de l'autre personne est reconnu dès le premier mot.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Protector: you are heard in your calls.** On recent Xiaomi phones, muting the microphone of a call mutes it for every app too: Phone looked for your voice through a few seconds of silence, then gave up. It now uses another switch, which only concerns the call.
- **Your real microphone stays in place until the replacement is checked.** Where the phone does not allow it, the call goes on as usual, with no gap.
- The "Mute" button stays yours during that check.
- On the loudspeaker, the echo of the other person is recognised from the first word.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.14.2

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **La touche « Muet » coupe de nouveau le vrai micro après une voix modifiée.** Quand cette voix s'arrêtait, la touche pouvait rester liée à elle : l'écran disait « Muet » et le micro restait ouvert, jusqu'au redémarrage de l'appli.
- Le son d'attente et le volume renforcé reviennent aussi après une voix modifiée.
- **Protector dans les appels normaux** : Téléphone glisse le signal dans votre voix, pendant que vous parlez, et votre enregistrement continue. Il faut Protector 0.10 ou plus récent.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **The "Mute" button shuts the real microphone again after a changed voice.** When that voice stopped, the button could stay tied to it: the screen said "Mute" and the microphone stayed open, until the app was started again.
- The sound on hold and the louder volume also come back after a changed voice.
- **Protector in ordinary calls**: Phone slips the signal into your voice while you speak, and your own recording goes on. It takes Protector 0.10 or newer.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.14.1

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Protector dans les appels normaux : c'est maintenant Téléphone qui glisse le signal dans votre voix**, pendant que vous parlez. Avant, la personne pouvait ne plus vous entendre. Il faut Protector 0.10, qui corrige sa part.
- Votre enregistrement continue, avec les deux voix.
- Un bouton « Voix protégée » s'affiche pendant l'appel. « On ne m'entend pas » rend votre vrai micro tout de suite, et rien ne recommence tout seul.
- **Les autorisations gardées par l'appli reviennent aussi après un arrêt forcé** : elle ne le reconnaissait pas toujours.
- Pendant une voix modifiée, l'enregistrement garde la voix de l'autre même sur les téléphones qui ne la donnent qu'une fois.
- Un micro pris par une autre appli en plein appel est remarqué, et remplacé. Et après une voix modifiée, l'appli peut rouvrir le micro elle-même, quoi qu'il arrive à la liaison.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Protector in ordinary calls: Phone now slips the signal into your voice itself**, while you speak. Before, the other person could stop hearing you. It takes Protector 0.10, which mends its own part.
- Your own recording goes on, with both voices.
- A "Protected voice" button shows during the call. "They can't hear me" gives your real microphone back at once, and nothing begins again by itself.
- **Permissions kept by the app also come back after a forced stop**: it did not always recognise one.
- With a changed voice, the recording keeps the other person's voice even on phones that hand it over only once.
- A microphone taken by another app in the middle of a call is noticed, and replaced. And after a changed voice, the app can open the microphone again by itself, whatever becomes of the link.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.14.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Rapide dès la mise à jour.** Android n'accélère une nouvelle version qu'une nuit où le téléphone charge. Avec la liaison, l'appli le lui demande tout de suite, sans gêner un appel.
- **Plus vivante sous le doigt.** Les touches du clavier changent de forme quand on appuie, et les menus, les fenêtres et les interrupteurs bougent comme des ressorts. « Moins de mouvement » garde tout calme.
- Les listes montrent leur forme dès l'ouverture, au lieu d'un rond qui tourne : rien ne saute quand les noms arrivent.
- **Quatre nouvelles formes pour les photos** (trèfle, soleil, feuille et bulle) et deux styles tout prêts, Jardin et Été.
- Moins de travail pour le téléphone quand une liste défile, et des pages vides plus accueillantes.
- Protector et les autres applis qui empruntent la liaison la retrouvent même si l'ancienne ne répond plus.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Fast from the first minute of an update.** Android only speeds up a new version some night while the phone charges. With the link, the app asks for it at once, never during a call.
- **Livelier under the finger.** The keys of the keypad change shape when pressed, and menus, windows and switches move on springs. "Less movement" keeps everything calm.
- Lists show their shape as soon as they open, instead of a turning ring: nothing jumps when the names arrive.
- **Four new shapes for pictures** (clover, sun, leaf and bubble) and two ready-made styles, Garden and Summer.
- Less work for the phone while a list goes by, and friendlier empty pages.
- Protector and the other apps that borrow the link find it again even when the old one no longer answers.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.13.7

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **La liaison sans Shizuku ne reste plus bloquée.** Une tentative coincée au démarrage du téléphone retenait toutes les suivantes : « Démarrer », le widget, la tuile et même un nouveau code ne faisaient plus rien. Chaque étape a maintenant une fin, et un appui relance toujours.
- Un bon code est dit bon : la notification n'affiche plus « Trop tard » à tort, et la page de la liaison montre ce que l'appli est en train de faire.
- Si le débogage sans fil ne répond plus, l'appli l'éteint et le rallume elle-même. Elle se relie aussi sans Wi-Fi quand le débogage réseau est déjà ouvert.
- **Vos autorisations tiennent mieux.** Elles reviennent aussi après un arrêt forcé, et les paramètres restreints ne sont à ouvrir qu'une fois. L'appli montre ce qu'elle garde, et ne remet jamais ce que vous avez retiré vous-même.
- Une fonction en pause parle de la liaison avancée, et plus seulement de Shizuku, dans les sept langues.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **The link without Shizuku no longer gets stuck.** One attempt caught while the phone was starting held back all those after it: "Start", the widget, the tile and even a new code did nothing any more. Every step now has an end, and a touch always starts again.
- A right code is said to be right: the notification no longer says "Too late" by mistake, and the page of the link shows what the app is doing.
- When wireless debugging stops answering, the app switches it off and on again by itself. It also connects without Wi-Fi when network debugging is already open.
- **Your permissions hold better.** They also come back after a forced stop, and restricted settings have to be opened only once. The app shows what it keeps, and never puts back what you took away yourself.
- A feature that is paused speaks of the advanced link, no longer only of Shizuku, in all seven languages.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.13.6

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- Open Flow, l'appli de dictée du même auteur, peut demander la liaison avancée à Téléphone, sans Shizuku. Téléphone la reconnaît à son nom et à sa signature, et refuse toutes les autres applis.
- La liaison avancée vérifie mieux qui l'appelle.
- Avec Protector, le bouton muet marche de nouveau pendant un appel : le micro ne se remet plus en muet tout seul.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- Open Flow, the dictation app by the same author, may ask Phone for the advanced link, without Shizuku. Phone knows it by its name and its signature, and refuses every other app.
- The advanced link checks its callers more closely.
- With Protector, the mute button works again during a call: the microphone no longer goes back to mute by itself.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.13.5

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- Améliorations de l'enregistrement des appels.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- Improvements to call recording.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.13.4

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- Améliorations de l'enregistrement des appels.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- Improvements to call recording.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.13.3

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- Améliorations de l'enregistrement des appels.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- Improvements to call recording.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.13.2

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- Améliorations de l'enregistrement des appels.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- Improvements to call recording.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.13.1

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- Améliorations de l'enregistrement des appels.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- Improvements to call recording.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.13.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **De vrais aperçus** : dans Personnaliser, deux téléphones montrent les vraies pages de l'appli, avec vos réglages : la liste, le clavier, l'appel entrant, l'appel en cours. Un appui les affiche en grand.
- **Écran d'appel à votre goût** : quatre dispositions (nom, portrait, bandeau, carte), trois formes de boutons, trois boutons Raccrocher, un panneau de verre sombre, quatre nouveaux fonds (bonbon, braise, lagon, lavande) et une nouvelle façon de répondre, avec deux grands boutons.
- **Six widgets de plus** : Ma journée, Recherche, Raccourcis, Souvent appelés, Appels de la semaine, Enregistrements. Celui d'une personne devient une vraie carte quand on l'élargit.
- **Des widgets à votre goût** : noir, coucher de soleil et transparent en plus, quatre formes d'icônes et trois sortes de coins.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 24 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Real previews**: in Personalise, two phones show the real pages of the app with your settings: the list, the keypad, the incoming call, the call. A touch shows them in full.
- **A call screen to your taste**: four arrangements (name, portrait, band, card), three shapes of buttons, three hang-up buttons, a panel of dark glass, four new backgrounds (candy, ember, lagoon, lavender) and a new way to answer, with two wide buttons.
- **Six more widgets**: My day, Search, Shortcuts, Often called, Calls of the week, Recordings. The one of a person becomes a real card when it is made wider.
- **Widgets to your taste**: black, sunset and clear as well, four shapes of icons and three kinds of corners.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 24 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.12.1

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Liaison sans Shizuku beaucoup plus sûre** : après l'association, l'appli réessaie elle-même jusqu'à ce que ça marche, sans vous redemander le code. Le widget, le réglage rapide et le rappel suivent aussi cette liaison, et un appui la relance.
- **Réglages plus légers** en affichage équilibré ou épuré : quatre lignes avec leur interrupteur à la place des quatre grandes tuiles.
- **Cartes du haut des pages** : les explications prennent toute la largeur, elles se lisent mieux.
- **Bibliothèques du jour** : Kotlin 2.5, Compose de décembre 2026, Android 37.2. Rien ne change à l'écran.
- **Espagnol, allemand, italien** : les nouveaux textes tutoient, comme le reste de l'appli.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 18 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **A much surer link without Shizuku**: once paired, the app tries again by itself until it works, without asking for the code again. The widget, the quick setting and the reminder follow this link too, and a touch starts it again.
- **Lighter settings** in the balanced and light displays: four rows with their switch in place of the four large tiles.
- **Cards at the top of pages**: explanations take the whole width and read better.
- **Libraries of the day**: Kotlin 2.5, Compose of December 2026, Android 37.2. Nothing changes on the screen.
- **Spanish, German, Italian**: the new texts now speak in the same tone as the rest of the app.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.12.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Sans Shizuku** : l'appli peut le remplacer elle-même, avec les mêmes fonctions. Deux minutes, une étape à la fois, et le code à six chiffres se tape dans une notification. Réglages > Liaison avancée.
- **Appels des autres applis** : WhatsApp, Signal, Telegram, Discord et les autres peuvent être enregistrés, les deux voix. Réglages > Enregistrement > Appels des autres applis. Une appli peut protéger son son : l'enregistrement le dit.
- **Copies ailleurs** : enregistrements et réglages copiés tout seuls dans le dossier de votre choix, Google Drive compris, avec le compte que vous voulez.
- **Transcription sur le téléphone** : sans clé ni internet, une fois le modèle téléchargé. En bas de la page des résumés.
- **Affichage épuré**, en option : moins de choses à l'écran, avec vos couleurs et votre verre. L'affichage habituel ne change pas.
- **Apparence** : vos propres styles à garder, à envoyer et à recevoir, force et deuxième couleur du fond, cartes, icônes, lignes d'appel, largeur de la barre, boutons d'appel, retour en arrière.
- **IA** : Grok s'ajoute aux services, et Mistral passe à ses nouveaux modèles d'écoute.
- **Corrigé** : le nom d'un contact ne passe plus sous les boutons quand la page défile.
- **Sous le capot** : un seul code pour les services d'IA, les téléchargements et le son, essais automatiques de chaque nouveauté sur téléphone simulé.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 18 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral, Cloudflare ou Grok) |
| Transcription sur le téléphone | Android 9 (API 28), 64 bits | Un modèle à télécharger une fois, de 60 à 574 Mo |
| Copies vers Google Drive ou un autre dossier | Android 9 (API 28) | L'appli du service, Drive par exemple |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Ne pas utiliser Internet | Android 9 (API 28) | Rien |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou l'appli elle-même (« Sans Shizuku ») |
| Enregistrer les appels des autres applis (expérimental) | Android 12 (API 31) | Shizuku ou l'appli elle-même, et un téléphone qui le permet |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Parler en texte (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Without Shizuku**: the app can take its place, with the same functions. Two minutes, one step at a time, and the six-digit code is typed in a notification. Settings > Advanced link.
- **Calls of other apps**: WhatsApp, Signal, Telegram, Discord and others can be recorded, both voices. Settings > Recording > Calls of other apps. An app may protect its sound: the recording says so.
- **Copies elsewhere**: recordings and settings copied by themselves to the folder you choose, Google Drive included, with the account you want.
- **Transcription on the phone**: without a key or the internet, once the model is downloaded. At the bottom of the summaries page.
- **Light display**, optional: less on the screen, with your colours and your glass. The usual display does not change.
- **Appearance**: your own styles to keep, send and receive, strength and second colour of the background, cards, icons, call rows, width of the bar, call buttons, one step back.
- **AI**: Grok joins the services, and Mistral moves to its new listening models.
- **Fixed**: the name of a contact no longer slides under the buttons as the page scrolls.
- **Under the hood**: one code for AI services, downloads and sound, and every new function tried on a simulated phone.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral, Cloudflare or Grok) |
| Transcription on the phone | Android 9 (API 28), 64-bit | A model to download once, from 60 to 574 MB |
| Copies to Google Drive or another folder | Android 9 (API 28) | The app of the service, Drive for instance |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the app itself ("Without Shizuku") |
| Recording the calls of other apps (experimental) | Android 12 (API 31) | Shizuku or the app itself, and a phone that allows it |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.11.3

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Sonnerie après l'accueil** : la sonnerie de secours, ajoutée dans la 1.10.1, pouvait couper le son de l'appelant quand elle se déclenchait. Elle est refaite autrement, et l'appli vérifie deux fois avant de s'en servir.
- **Mise en attente** : Shizuku est réveillé dès le début de l'appel, pour que votre son parte tout de suite.

### Quel Android pour quoi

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
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Ringing after the welcome**: the fallback ringing added in 1.10.1 could cut the caller's sound when it was used. It is made in another way, and the app looks twice before using it.
- **Putting on hold**: Shizuku is woken at the beginning of the call, so that your sound starts at once.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.11.2

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Parler en texte** : l'écran ne bouge plus avec le clavier. Le nom, les boutons et leurs tailles restent en place, le clavier glisse par-dessus les boutons du bas, et seul le champ de texte monte avec lui. La conversation se lit depuis le bas, comme dans une messagerie.
- **Assistant** : même correction quand vous lui écrivez pendant un appel.

### Quel Android pour quoi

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
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Typed calls**: the screen no longer jumps with the keyboard. The name, the buttons and their sizes stay where they are, the keyboard slides over the buttons at the bottom, and only the text field rises with it. The conversation is read from the bottom, as in a messaging app.
- **Assistant**: the same correction when you write to it during a call.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.11.1

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Voix pas encore prête** : si un appel arrive juste après un changement de texte ou une mise à jour, l'appelant entend la musique tout de suite, et l'accueil dès que la voix est prête. Avant, le téléphone sonnait sans l'accueil.

### Quel Android pour quoi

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
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Voice not ready yet**: when a call comes right after a change of text or an update, the caller hears the music at once, and the welcome as soon as the voice is ready. Before, the phone rang without the welcome.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.11.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Mise en attente** : pendant un appel, « Attente » fait entendre votre musique, un fichier, votre voix ou un texte à la personne. À activer dans Réglages > Appels > Mise en attente. Demande Shizuku.
- **Le parcours de l'appelant** : chaque accueil se règle étape par étape, dans l'ordre où l'appelant les vit : accueil, musique et attente, sonnerie, annonce, message.
- **Sons à la suite** : un jingle, puis un texte, puis votre voix. Chaque son se répète jusqu'à 20 fois, avec la pause et le volume de votre choix.
- **Plusieurs musiques**, l'une après l'autre ou dans le désordre, avec leur volume.
- **Attente jusqu'à 10 minutes**, ou n'importe quelle durée tapée à la main. Un message « merci de patienter » peut revenir régulièrement, et le téléphone peut sonner par moments plutôt que sans arrêt.
- **Touches au choix** : finir, recommencer, réécouter son message, ou laisser un message sans attendre.
- **Décrocher plus tard** : le téléphone sonne d'abord comme d'habitude, et le standard répond après 3 à 20 secondes.
- **Voix** : choix parmi celles du téléphone, vitesse et hauteur.
- **Message** : le silence qui le termine se règle, et il peut durer 10 minutes.

### Quel Android pour quoi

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
| Mode standard, répondeur, son de mise en attente (expérimental) | Android 13 (API 33) | Shizuku et un téléphone qui le permet. L'IA est facultative |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Putting on hold**: during a call, "Hold" plays your music, a file, your voice or a text to the other person. Turn it on in Settings > Calls > Putting somebody on hold. Needs Shizuku.
- **The way of the caller**: every reception is set step by step, in the order the caller goes through them: welcome, music and waiting, ringing, announcement, message.
- **Sounds in a row**: a jingle, then a text, then your voice. Each sound repeats up to 20 times, with the pause and the volume you like.
- **Several pieces of music**, one after the other or in random order, with their own volume.
- **Up to 10 minutes of waiting**, or any duration typed by hand. A "please hold" message can come back regularly, and the phone can ring from time to time instead of all the time.
- **Keys of your choice**: end the message, begin again, listen to it, or leave one without waiting.
- **Answer later**: the phone first rings as usual, and the switchboard answers after 3 to 20 seconds.
- **Voice**: choose among those of the phone, their speed and their pitch.
- **Message**: the silence that ends it can be set, and it may last 10 minutes.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard, answering machine, sound on hold (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.10.1

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Touches # et 1** : la détection est refaite. Un appui court, faible ou dans le bruit est pris, et en plus de neuf heures de voix et de bruits enregistrés, rien n'a été pris pour un dièse. Si votre réseau envoie le nom de la touche au lieu de son bruit, l'appli le lit dans le téléphone, avec Shizuku.
- **Dièse pendant l'annonce** : l'appelant qui la connaît passe directement au bip.
- **Sonnerie après l'accueil** : l'appli vérifie qu'elle sort bien du haut-parleur, au volume que vous avez réglé, et la relance autrement si ce n'est pas le cas. Si l'écran d'appel ne s'ouvre pas, elle le redemande.
- **Vibreur et silencieux** : ils valent aussi pour ces appels, et la page Standard le rappelle quand votre téléphone est dans ce mode.
- **Deux appels en même temps** : le premier garde la musique tant que le second sonne, et l'écran dit que quelqu'un est au standard.
- **Logs** : chaque touche entendue y est notée, avec sa durée et sa netteté.

### Quel Android pour quoi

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

**English**

- **# and 1 keys**: heard in a new way. A short, faint or noisy press is taken, and in more than nine hours of recorded voices and noises nothing was taken for a #. If your network sends the name of the key instead of its sound, the app reads it in the phone, with Shizuku.
- **# during the announcement**: a caller who knows it goes straight to the beep.
- **Ringing after the welcome**: the app checks that it really comes out of the loudspeaker, at the volume you set, and rings in another way if it does not. If the call screen does not open, it asks again.
- **Vibrate and silent**: they count for these calls too, and the Switchboard page says so when your phone is in that mode.
- **Two calls at once**: the first one keeps the music while the second one rings, and the screen says that somebody is with the switchboard.
- **Logs**: every key that was heard is written down, with its length and how clear it was.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard and answering machine (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.10.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Mode standard** (Réglages, Standard) : l'appel est pris tout de suite à votre place, sans sonner ni s'afficher. L'appelant entend votre accueil et une musique, votre micro reste fermé, puis le téléphone sonne après le délai que vous avez choisi. Arrêté tant que vous ne l'activez pas.
- **Répondeur** : si personne ne répond, ou si vous refusez l'appel, l'appelant entend votre annonce, un bip, et laisse un message. La touche # le termine, la touche 1 le recommence. Il arrive dans une notification, s'écoute sans ouvrir l'appli, et se retrouve dans la liste d'appels.
- **Chaque son se remplace** : un texte dit par la voix du téléphone ou celle de votre IA, un fichier audio, votre propre voix enregistrée dans l'appli, ou rien. Quatre musiques d'attente sont fournies.
- **Qui et quand** : autant d'accueils que vous voulez, chacun avec ses personnes (tout le monde, hors contacts, contacts, numéros masqués, certains numéros, plages de numéros, et des exceptions), ses jours et ses heures, sa carte SIM et ses sons.
- **Présent ou absent** : d'un geste, plus rien ne sonne et chacun peut laisser un message.
- **En voiture** : relié à une voiture, le téléphone y sonne tout de suite, comme d'habitude. Réglable.
- **Après un appel aux secours** : pendant une heure, rien ne répond à votre place et aucun filtre ne refuse, même en mode hors ligne, car ils peuvent rappeler de n'importe quel numéro. Seuls les numéros que vous avez bloqués vous-même le restent.
- **Plusieurs langues** : un appelant étranger entend l'accueil dans sa langue, si elle fait partie des vôtres.
- **Essayer comme un appelant** : tout le déroulé sur votre téléphone, message compris, sans passer d'appel.
- **Trois widgets** (Standard, Messages vocaux, Présent ou absent) et un bouton dans les réglages rapides.
- **Parler en texte** : votre phrase de présentation est gardée prête d'un appel à l'autre et part sans attendre. Une voix lente à se réveiller est attendue plus longtemps au lieu d'être abandonnée.
- **Langue** : les notifications et les widgets gardent la langue choisie dans l'appli, même quand elle est fermée. Ils reprenaient parfois celle du téléphone.
- **À savoir** : il faut Shizuku et un téléphone où « Parler en texte » fonctionne. Pour le réseau, l'appel est décroché dès l'accueil. Les touches # et 1 sont reconnues à leur son, que certains réseaux ne transmettent pas : raccrocher termine toujours le message. Le mode standard est nouveau : il a été essayé sur un téléphone simulé, pas encore sur un vrai.

### Quel Android pour quoi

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

**English**

- **Switchboard** (Settings, Switchboard): calls are answered at once in your place, without a ring or a screen. The caller hears your welcome and some music, your microphone stays shut, then the phone rings after the delay you chose. Off until you switch it on.
- **Answering machine**: if nobody answers, or if you decline, the caller hears your announcement, a beep, and leaves a message. The # key ends it, the 1 key begins it again. It arrives in a notification, can be played without opening the app, and stands with its call in the call list.
- **Every sound can be replaced**: words said by the voice of the phone or of your AI service, a sound file, your own voice recorded in the app, or nothing. Four pieces of music come with it.
- **Who and when**: as many receptions as you like, each with its people (everybody, strangers, contacts, hidden numbers, certain numbers, ranges of numbers, and exceptions), its days and hours, its SIM card and its sounds.
- **There or away**: in one touch nothing rings any more, and everybody may leave a message.
- **In a car**: connected to a car, the phone rings there at once, as usual. Can be changed.
- **After an emergency call**: for an hour nothing answers in your place and no filter refuses, not even in offline mode, because help may call back from any number. Only the numbers you blocked yourself stay blocked.
- **Several languages**: a caller from abroad hears the welcome in their own language, if it is one of yours.
- **Try it as a caller**: the whole course of a call on your phone, message included, without placing one.
- **Three widgets** (Switchboard, Voice messages, There or away) and a button in the quick settings.
- **Speak by text**: your first sentence is kept ready from one call to the next and is said without a wait. A voice that is slow to wake up is waited for longer instead of being given up.
- **Language**: notifications and widgets keep the language chosen in the app, even when it is closed. They sometimes went back to the one of the phone.
- **Good to know**: it takes Shizuku and a phone on which Speak by text works. For the network the call is answered from the welcome on. The # and 1 keys are recognised by their sound, which some networks do not carry: hanging up always ends the message. The switchboard is new: it was tried on a simulated phone, not on a real one yet.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard and answering machine (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.9.2

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Parler en texte, sans attendre** : la voix commence dès ses premières syllabes prêtes, au lieu d'attendre la phrase entière. La phrase suivante se prépare pendant que l'autre est dite, et la langue est trouvée pendant que vous écrivez. Si vous envoyez un message pendant la présentation, elle s'arrête après sa première phrase.
- **Voix de votre service d'IA** : elle arrive au fil de l'eau (Gemini). Si elle tarde plus de 3 secondes, la voix du téléphone prend le relais.
- **Haut-parleur** : un seul appui suffit, et le bouton montre tout de suite ce que vous avez choisi. Pendant « Parler en texte », la voix modifiée et l'assistant, c'était Android qui ignorait la demande : l'appli déplace maintenant le son elle-même.
- **Écouter l'assistant** : quand vous arrêtez d'écouter, le son s'arrête vraiment, sans haut-parleur qui revient plus tard.
- **Clavier ouvert** : le haut-parleur et le bouton rouge restent à portée pendant que vous écrivez.
- **Voix en retard** : si la voix du téléphone ne répond pas à temps, l'appli le dit, et un appui sur la phrase la redit.
- **Logs** : une catégorie à part dans les réglages, sous les mises à jour. Tout ce que fait l'appli y est noté en temps réel (écrans, boutons, appels, son, IA, Shizuku, erreurs, plantages), à filtrer, copier ou partager. Aucun nom, numéro, message ni clé, et rien ne quitte le téléphone sans vous.
- **Autorisations remises toute seule** : elles reviennent maintenant aussi quand on réinstalle la même version, et pas seulement une plus récente.
- **Shizuku s'arrête souvent ?** Un nouveau bloc dans la page Shizuku montre ce qui le coupe et ce qui est déjà bien réglé : débogage USB, batterie, délai d'autorisation, câble USB et, sur Xiaomi, l'analyse de l'appli Sécurité.
- **« Tout vérifier » va plus loin** : il dit si Shizuku a le droit de donner des autorisations. Sur Xiaomi, il faut pour cela « Débogage USB (paramètres de sécurité) » dans les options pour les développeurs. Il ne coupe plus le lien si un appel est en cours.
- **Android 17** : la page dit franchement que Shizuku n'y repart souvent pas seul après un redémarrage, un défaut connu de Shizuku.
- **Puces MediaTek** : la partie lancée par Shizuku résiste mieux aux systèmes modifiés par ces marques.
- **Déjà dans la 1.9.1** : le deuxième chemin vers Shizuku, le lien qui revient tout seul, la console à partager, l'administrateur de l'appareil.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 15 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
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
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Speak by text, without the wait**: the voice starts as soon as its first syllables are ready instead of waiting for the whole sentence. The next sentence is prepared while the other is being said, and the language is found while you type. If you send a message during the introduction, it stops after its first sentence.
- **Voice of your AI service**: it arrives as it is made (Gemini). If it takes more than 3 seconds, the phone's own voice takes over.
- **Loudspeaker**: one touch is enough, and the button shows at once what you chose. During Speak by text, the changed voice and the assistant, Android was ignoring the request: the app now moves the sound itself.
- **Listening in on the assistant**: when you stop listening, the sound really stops, and no loudspeaker comes back later.
- **Keyboard open**: the loudspeaker and the red button stay within reach while you type.
- **Late voice**: if the phone's voice does not answer in time, the app says so, and a touch on the sentence says it again.
- **Logs**: a category of its own in the settings, under the updates. Everything the app does is written there in real time (screens, buttons, calls, sound, AI, Shizuku, errors, crashes), to filter, copy or share. No name, number, message or key, and nothing leaves the phone without you.
- **Permissions that come back by themselves**: they now also come back when the same version is installed again, not only a newer one.
- **Does Shizuku stop often?** A new block in the Shizuku page shows what stops it and what is already set right: USB debugging, battery, the authorisation time limit, the USB cable and, on Xiaomi, the scan of the Security app.
- **"Check everything" goes further**: it tells whether Shizuku may give permissions at all. On Xiaomi this needs "USB debugging (Security settings)" in the developer options. It no longer cuts the link while a call is in progress.
- **Android 17**: the page says plainly that Shizuku often does not start again by itself there after a reboot, a known fault of Shizuku.
- **MediaTek chips**: the part that Shizuku starts copes better with the systems these brands have modified.
- **Already in 1.9.1**: the second way in for Shizuku, the link that comes back by itself, the console to share, the device administrator.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.9.1

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Shizuku qui « fonctionne » puis plus** : sur les Xiaomi, Redmi et Poco à puce MediaTek, et sur d'autres marques, le système fait planter la partie de l'appli que Shizuku doit lancer, alors que tout paraît autorisé. L'appli a maintenant son propre chemin, qui évite ce plantage, et choisit toute seule celui qui marche.
- **Un lien perdu revient tout seul** : si cette partie s'arrête, l'appli le voit et la relance. Avant, elle se croyait encore reliée. « Fonctionne » n'est plus affiché que si elle a vraiment répondu.
- **Console Shizuku** (Réglages, Shizuku) : tout ce qui se passe, en direct, avec les raisons données par le téléphone. « Tout vérifier » teste chaque étape. Le tout se copie ou se partage en un fichier, numéros masqués.
- **Ne plus rien perdre** : trois réglages dans la page Shizuku.
  - Remettre vos autorisations toute seule après une mise à jour ou un redémarrage, paramètres restreints et accessibilité compris.
  - Administrateur de l'appareil : Android ne met plus l'appli en veille. Aucun pouvoir sur le téléphone, et à couper avant de désinstaller.
  - Aider Shizuku à rester allumé et à repartir après un redémarrage.
- **Paramètres restreints** : l'appli dit s'ils sont déjà autorisés (Android cache alors le menu) et, sinon, comment faire apparaître ce menu.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 15 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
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
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Shizuku that "works" and then does not**: on Xiaomi, Redmi and Poco phones with a MediaTek chip, and on other brands, the system crashes the part of the app that Shizuku has to start, while everything looks allowed. The app now has its own way in, which avoids that crash, and picks the one that works by itself.
- **A lost link comes back by itself**: when that part stops, the app notices and starts it again. Until now it believed it was still connected. "Works" is only shown once it has really answered.
- **Shizuku console** (Settings, Shizuku): everything that happens, live, with the reasons the phone gives. "Check everything" tests each step. All of it can be copied, or shared as a file, with numbers hidden.
- **Stay in place**: three settings in the Shizuku page.
  - Put your permissions back by itself after an update or a reboot, restricted settings and accessibility included.
  - Device administrator: Android no longer puts the app to sleep. No power over the phone, and to be switched off before uninstalling.
  - Help Shizuku stay on and start again after a reboot.
- **Restricted settings**: the app tells whether they are already allowed (Android hides the menu then) and, if not, how to make that menu appear.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.9.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Parler en texte** : vous écrivez, une voix le dit à l'autre personne. Votre micro reste coupé du début à la fin, et vous l'entendez comme d'habitude. Le bouton se trouve dans l'appel, et aussi quand ça sonne pour décrocher sans dire un mot. À activer dans les réglages.
  - **La voix** : celle du téléphone, immédiate, gratuite et sans Internet, ou celle de l'IA, plus naturelle.
  - **Ce que dit l'autre** : simplement écouté, transcrit par la reconnaissance vocale du téléphone, sans IA, ou transcrit par l'IA, plus juste. Le choix se change aussi en plein appel.
  - **Première phrase** au choix : « Bonjour, je suis l'assistant d'appel automatique de votre interlocuteur… », la vôtre, ou aucune.
  - Phrases toutes prêtes, petit son pendant que vous écrivez, voix coupée d'un geste, conversation gardée dans l'historique, et retour à votre vraie voix à tout moment.
- **Plusieurs langues** : cochez celles que vous attendez dans « Langues de vos appels ». L'assistant, la voix et les transcriptions suivent la personne : si elle parle anglais, la réponse vient en anglais, avec une voix anglaise. Un numéro étranger inconnu est accueilli dans sa langue. Avant, tout partait de la langue de l'appli.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 15 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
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
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Speak by text**: you type, a voice says it to the other person. Your microphone stays off from start to end, and you hear them as usual. The button is in the call, and also while it rings, to answer without a word. Switch it on in the settings.
  - **The voice**: the phone's, immediate, free and without the internet, or the AI's, more natural.
  - **What the other person says**: just heard, written down by the phone's own speech recognition, without AI, or written down by the AI, more accurate. The choice can also be changed during the call.
  - **First sentence** of your choice: "Hello, I am the automatic call assistant of the person you are talking to…", your own, or none.
  - Ready-made sentences, a soft sound while you type, the voice stopped with one tap, the conversation kept in the history, and back to your real voice at any time.
- **Several languages**: tick those you expect in "Languages of your calls". The assistant, the voice and the transcripts follow the person: if they speak English, the answer comes in English, with an English voice. An unknown number from abroad is greeted in its own language. Until now, everything started from the language of the app.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.8.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **L'assistant répond quand vous le décidez** : pour les appels suspects, les numéros inconnus, vos contacts uniquement ou tous les appels ; à chaque appel, au premier seulement, à partir du deuxième ou du troisième appel d'une même personne ; tout le temps, quand le téléphone est en silencieux ou entre deux heures choisies. Vous réglez aussi combien de temps ça sonne avant, et vos favoris peuvent toujours sonner.
- **Transcription plus juste** : chaque phrase de l'autre personne est enregistrée, puis écrite à partir du son, dans votre langue. Un « j'ai pas compris » ne devient plus de l'espagnol. Le texte provisoire est affiché en plus pâle, et le résumé attend le texte définitif. Le son est effacé juste après.
- **Groq et Gemini ensemble** : l'appli choisit le meilleur pour chaque tâche, ou vous le choisissez (qui mène la conversation, qui l'écrit). Groq utilise maintenant son modèle le plus précis, puis le second quand le premier est à court.
- L'assistant ne conclut plus que l'appelant parle une autre langue à cause d'un mot mal entendu, et répète plus simplement quand on ne l'a pas compris.
- Un modèle retiré par Groq est remplacé.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 15 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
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
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **The assistant answers when you decide**: suspicious calls, unknown numbers, your contacts only or every call; each time, only the first call, or from the second or third call of the same person on; at any time, when the phone is silent or between two times. You also set how long it rings first, and your favourites can always ring.
- **More accurate transcript**: each sentence of the other person is recorded, then written from the sound, in your language. A short "I didn't get that" no longer turns into Spanish. The first guess is shown paler, and the summary waits for the final text. The sound is erased right after.
- **Groq and Gemini together**: the app picks the best for each task, or you do (who leads the conversation, who writes it down). Groq now uses its most accurate model, then the second one when the first has run out.
- The assistant no longer decides that the caller speaks another language because of one word badly heard, and says things more simply when it was not understood.
- A model withdrawn by Groq is replaced.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.7.1

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Ne pas utiliser Internet** : un nouvel interrupteur, au premier lancement et dans les réglages, pour garder l'appli entièrement sur le téléphone. Il demande confirmation et dit ce qui s'arrête : résumés par IA, assistant, mises à jour, nouveaux numéros antispam, téléchargement des voix. Les appels, les contacts, l'enregistrement, l'antispam déjà là et le reste continuent.
- Si vous touchez une fonction qui a besoin d'Internet, l'appli le dit et propose de le réactiver. Vos clés et vos réglages sont gardés et reviennent tels quels.
- L'appli n'envoie plus rien avant la fin du premier lancement : le choix vient d'abord.
- Android continue de synchroniser vos contacts Google si vous l'y autorisez : cela ne dépend pas de l'appli.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 15 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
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
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Do not use the internet**: a new switch, at first launch and in the settings, that keeps the app entirely on the phone. It asks first and says what stops: AI summaries, the assistant, updates, new spam numbers, the download of voices. Calls, contacts, recording, the spam protection already there and the rest go on.
- Touch something that needs the internet, and the app says so and offers to allow it again. Your keys and settings are kept and come back as they were.
- The app sends nothing before the end of the first launch: the choice comes first.
- Android still syncs your Google contacts if you let it: that does not depend on the app.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.7.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Mises à jour depuis l'appli** : elle regarde chaque jour si une nouvelle version est sortie et vous prévient. Un bouton la télécharge et l'installe, sans rien perdre. Elle peut aussi le faire toute seule en Wi-Fi, ou ne rien chercher. Réglages → Mises à jour. Le fichier doit porter la signature de l'auteur, sinon rien n'est installé.
- **Icône de l'appli au choix** : douze logos (pastille, combiné, ondes, bulle, clavier, cadran, cœur, étoile, chat, fantôme, fusée, couronne) dans dix couleurs. Réglages → Personnaliser → Icône.
- **Atelier d'icônes** : plus de 1 400 symboles à chercher par leur nom, les emojis, vos lettres ou votre image, avec toutes les couleurs, des motifs et la taille que vous voulez. L'icône se place sur l'écran d'accueil à côté de l'officielle et change quand vous la modifiez : Android ne laisse pas une appli prendre une image libre comme icône officielle, même avec Shizuku.
- **Téléphones rootés : Shizuku n'est plus obligatoire.** Réglages → Shizuku → « Utiliser le root au lieu de Shizuku ». Expérimental : essayé sur un téléphone simulé, pas encore sur un vrai. Désactivé au départ.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 15 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral ou Cloudflare) |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Icône : 12 logos, 10 couleurs | Android 9 (API 28) | Rien |
| Atelier d'icônes | Android 9 (API 28) | Un écran d'accueil qui accepte les raccourcis |
| Mise à jour depuis l'appli | Android 9 (API 28), sans question dès Android 12 (API 31) | Autoriser l'appli à installer ses mises à jour |
| Root à la place de Shizuku (expérimental) | Android 12 (API 31) | Un téléphone rooté |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou la liaison ADB intégrée |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Updates from the app**: it looks for a new version each day and tells you. One button downloads and installs it, and nothing is lost. It can also do it by itself on Wi-Fi, or not look at all. Settings → Updates. The file must bear the author's signature, otherwise nothing is installed.
- **Your choice of app icon**: twelve logos (disc, handset, waves, bubble, keypad, dial, heart, star, cat, ghost, rocket, crown) in ten colours. Settings → Personalise → App icon.
- **Icon studio**: more than 1,400 symbols to search by name, emoji, your letters or your picture, with every colour, patterns and the size you want. The icon goes on the home screen beside the official one and changes when you change it: Android does not let an app take a free picture as its official icon, not even with Shizuku.
- **Rooted phones: Shizuku is no longer required.** Settings → Shizuku → "Use root instead of Shizuku". Experimental: tried on a simulated phone, not yet on a real one. Off at first.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.6.1

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Annuler un enregistrement automatique** : si vous l'arrêtez dans les 3 premières secondes, rien n'est gardé. Au-delà, il est enregistré normalement. La durée se règle de 1 à 30 secondes, ou « Toujours garder » : Réglages → Enregistrement automatique.
- Le bouton Enregistrer répond tout de suite quand on arrête.
- Corrigé : un enregistrement arrêté pendant son démarrage pouvait continuer tout seul.
- Avec la voix modifiée, l'enregistrement démarre tout de suite, même si personne ne parle.
- La voix modifiée ne se propose plus quand deux appels sont en cours.
- **Données mobiles** : résumés, listes et téléchargements marchent en 4G et 5G comme en Wi-Fi. Si l'économiseur de données d'Android bloque l'appli, elle le signale. Un essai dans « Tester ce téléphone » dit si votre téléphone laisse passer l'appli.
- VoiceMaude, d'où vient la voix modifiée, est créditée dans l'appli et dans le README, refait en plus simple.
- Traductions : tutoiement ou vouvoiement unifié en allemand, en espagnol et en italien, et titres longs affichés en entier.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 15 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral ou Cloudflare) |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou la liaison ADB intégrée |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Taking back an automatic recording**: stop it within the first 3 seconds and nothing is kept. After that, it is saved as usual. The delay can be set from 1 to 30 seconds, or "Always keep": Settings → Automatic recording.
- The Record button answers at once when you stop.
- Fixed: a recording stopped while it was starting could go on by itself.
- With the changed voice, recording starts at once, even when nobody speaks.
- The changed voice is no longer offered while two calls are going on.
- **Mobile data**: summaries, lists and downloads work on 4G and 5G as on Wi-Fi. If Android's data saver holds the app back, it says so. A check in "Test this phone" tells whether your phone lets the app through.
- VoiceMaude, where the changed voice comes from, is credited in the app and in the README, rewritten to be simpler.
- Translations: one form of address throughout in German, Spanish and Italian, and long titles shown whole.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.6.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

**Français**

- **Voix modifiée pendant les appels**, essayée d'abord dans la bêta. Quinze voix, avec réglage de la hauteur. **Désactivée au départ** : Réglages → Appels → Voix modifiée. Elle ne change que si vous appuyez sur le bouton, le temps d'un appel, et jamais pour les urgences.
- Elle se prépare et s'écoute pendant que ça sonne. Votre vrai micro reste coupé d'ici là.
- Les enregistrements contiennent ce que l'autre a vraiment entendu, donc la voix modifiée.
- Si le micro lâche pendant l'appel, l'appli en retrouve un autre. Si tout s'arrête, votre vraie voix revient et le téléphone est rendu comme avant.
- Traductions revues dans les 7 langues : les pages de la voix modifiée, et la ponctuation propre à chaque langue.
- La page Shizuku ne montre que ce qui est possible sur votre version d'Android.

### Quel Android pour quoi

| Fonction | À partir de | Ce qu'il faut |
|---|---|---|
| Appels, contacts, antispam, mode hors ligne, 15 widgets, personnalisation | Android 9 (API 28) | Choisir Téléphone comme appli par défaut |
| Enregistrer par le micro (surtout votre voix) | Android 9 (API 28) | Le réglage d'accessibilité de l'appli |
| Résumé d'appel par IA | Android 9 (API 28) | Internet et votre propre clé (Gemini, Groq, Mistral ou Cloudflare) |
| Verre liquide | Android 12 (API 31), complet dès Android 13 (API 33) | Rien. Avant : affichage simple et léger |
| Couleurs du fond d'écran | Android 12 (API 31) | Rien |
| Enregistrer les deux voix | Android 12 (API 31) | Shizuku, ou la liaison ADB intégrée |
| Entendre l'autre plus fort que le maximum | Android 12 (API 31) | Shizuku. Avant : volume au maximum |
| Assistant qui répond (expérimental) | Android 13 (API 33) | Shizuku, une clé d'IA et un téléphone qui le permet |
| Voix modifiée pendant un appel | Android 13 (API 33), 64 bits | Shizuku, 57 Mo de voix à télécharger une fois et un téléphone qui le permet |
| Essayer les voix modifiées sur soi | Android 9 (API 28), 64 bits | Les voix téléchargées |

**Shizuku** est une appli gratuite et facultative, sans root. Elle se lance sans ordinateur dès Android 11, et il faut la relancer après chaque redémarrage. Elle permet aussi d'accorder toutes les autorisations en un geste et de régler les appels Wi-Fi depuis l'appli. **Sur Android 9, 10 et 11**, Téléphone marche sans elle : les fonctions du tableau qui en ont besoin ne commencent qu'à Android 12.

**Langues** : 7, traduites en entier. Français, anglais, espagnol, allemand, italien, portugais, et arabe avec affichage de droite à gauche. Le choix se fait dans l'appli sur toutes les versions, et aussi dans les réglages d'Android dès la version 13.

**Vérifié sur** : Android 9 et 16 simulés, et un Xiaomi 15. Les autres téléphones devraient marcher, sans avoir été essayés.

**English**

- **Changed voice during calls**, tried in the beta first. Fifteen voices, with adjustable pitch. **Off at first**: Settings → Calls → Changed voice. It only changes when you press the button, for one call, and never in emergency calls.
- It can be prepared and listened to while it rings. Your real microphone stays shut until then.
- Recordings hold what the other person really heard, so the changed voice.
- If the microphone fails during the call, the app finds another one. If everything stops, your own voice comes back and the phone is left as it was.
- Translations reviewed in the 7 languages: the changed voice pages, and the punctuation proper to each language.
- The Shizuku page only shows what your version of Android can do.

### Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

## 1.5.0

À installer par-dessus la version précédente, sans rien perdre / Installs over the previous version and keeps everything.

- **Android 9 et plus récents** (Android 10 avant). Les téléphones anciens ont une version simple et légère de l'affichage, les récents gardent tout le verre liquide. Une seule APK pour tous les processeurs.
- Le projet s'appelle Yet Another Dialer (YAD). L'appli reste « Téléphone ».
- **Android 9 and later** (it was 10). Older phones get a plain, light display, recent ones keep all the liquid glass. One APK for every processor.
- The project is called Yet Another Dialer (YAD). The app stays "Phone".

## 1.4.2

À installer par-dessus la 1.4.1 ou la 1.3.0, sans rien perdre / Installs over 1.4.1 or 1.3.0 and keeps everything.

- Quand le verre liquide, les animations ou les écrans qui suivent le doigt sont coupés, une carte dans Réglages dit par quel réglage, et « Tout remettre » les ramène d'un geste.
- When the liquid glass, the animations or the pages that follow the finger are off, a card in Settings says which setting did it, and one touch brings everything back.

## 1.4.1

Remplace la 1.4.0, publiée avec une signature différente et que votre téléphone refusait d'installer. / Replaces 1.4.0, published with another signature, which phones refused to install.

À installer par-dessus la 1.3.0, sans rien perdre / Installs over 1.3.0 and keeps everything.

**Français**

- IA : plusieurs services en même temps (Gemini, Groq, Mistral, Cloudflare), jusqu'à 5 clés chacun. Quand l'un est surchargé, à court de quota ou en panne, le suivant répond tout de suite, pour les résumés comme pour l'assistant. La page montre l'état de chaque clé et quand elle sera réessayée.
- IA : si tous les services sont pris en même temps, le résumé est refait tout seul quelques minutes plus tard.
- Contacts en double : l'appli retrouve aussi les fiches au même numéro ou à la même adresse e-mail. Celles qui sont sûres se fusionnent d'un geste, les autres sont à vérifier une par une. Vous choisissez le nom gardé, « Annuler » revient en arrière, et « Pas la même personne » n'est plus jamais proposé.
- Fiche d'un contact : « Séparer » défait une fusion.
- Photos et infos : l'appli les cherche dans toutes les fiches d'une personne, d'où qu'elles viennent (Google, téléphone, SIM, autre compte), même quand Android oublie de les choisir. La fiche montre aussi les messageries, le service, les champs personnalisés de Google et la prononciation.
- Carte SIM : les contacts qui ne sont que sur la carte sont signalés et s'affichent d'un geste.
- Retour : une flèche bien visible en haut, et un bouton sous le pouce en bas à gauche, qui s'efface pendant la lecture. Il se coupe dans Personnaliser.
- Voix de l'autre plus forte : un réglage discret (Appels, « Pendant l'appel »), éteint au départ. Il met le volume au maximum et, avec Shizuku, amplifie un peu la voix reçue. Expérimental.
- Shizuku est vraiment facultatif : au premier lancement, une page dit ce qu'on manque et se passe d'un geste. Dans les réglages, ce qui en dépend est grisé et expliqué.
- Batterie : les widgets ne réveillent plus le téléphone toutes les demi-heures, et les pages laissées ouvertes ne travaillent plus en arrière-plan.

**English**

- AI: several services at once (Gemini, Groq, Mistral, Cloudflare), up to 5 keys each. When one is overloaded, out of quota or down, the next answers right away, for summaries and for the assistant. The page shows how each key is doing and when it is tried again.
- AI: when every service is busy at once, the summary is made again by itself a few minutes later.
- Duplicate contacts: entries with the same number or e-mail address are found too. The sure ones are merged in one touch, the others are for you to check. You choose the name to keep, "Undo" goes back, and "Not the same person" is never proposed again.
- Contact page: "Separate" undoes a merge.
- Pictures and details: looked for in every entry of a person, wherever it comes from (Google, phone, SIM, another account), even when Android forgets to choose them. The page also shows messengers, department, custom fields from Google and pronunciation.
- SIM card: contacts that are only on the card are pointed out and shown in one touch.
- Back: a clearly visible arrow at the top, and a button within thumb reach at the bottom left that steps aside while you read. It can be turned off in Personalise.
- Louder voice of the other person: a discreet setting (Calls, "During calls"), off at first. It puts the volume at its highest and, with Shizuku, slightly amplifies the voice received. Experimental.
- Shizuku is truly optional: at first launch, one page says what is missed without it and can be skipped. In the settings, what depends on it is greyed and explained.
- Battery: widgets no longer wake the phone every half hour, and pages left open no longer work in the background.

## 1.3.0

À installer par-dessus la 1.2.0, sans rien perdre / Installs over 1.2.0 and keeps everything.

**Français**

- Assistant : une vraie conversation. Il laisse finir, réfléchit, relance, et ne dit plus au revoir après une seule phrase. Deux notes douces font patienter pendant qu'il réfléchit. Réponses plus rapides, rythme et voix au choix, jusqu'à 15 minutes.
- Assistant : votre micro est coupé plus fermement et le reste pendant tout l'appel. Au premier appel, l'appli demande ce qu'entend l'autre personne et se corrige selon la réponse.
- Contacts : chaque personne n'apparaît qu'une fois, avec l'endroit où elle est enregistrée (téléphone, SIM, Google…). Page des doublons, copie de tous les contacts Google sur le téléphone, tri par nom ou prénom, photos nettes.
- Appui long sur un contact : sélectionner, partager, effacer, modifier, fusionner, mettre en favori.
- « Souvent appelés » : on peut retirer quelqu'un ou masquer la liste. Trois tailles de tuiles.
- Verre et boutons répondent dès que le doigt se pose. Sur la barre, la goutte vient sous le doigt et les écrans la suivent en direct.
- Le mode mort devient le mode hors ligne. Le widget Shizuku tient en un bouton : il vérifie, et ouvre Shizuku s'il est arrêté. La notification de Shizuku ouvre toujours une page claire.
- Nouvelle page Accessibilité, avec un affichage simple en un geste. Numéros bloqués, messagerie et doublons à portée de main dans les réglages.
- Clavier physique, souris et clic droit, contraste et animations suivent les réglages d'Android.

**English**

- Assistant: a real conversation. It lets people finish, thinks, asks further, and no longer says goodbye after one sentence. Two soft notes while it thinks. Faster answers, a choice of pace and voice, up to 15 minutes.
- Assistant: your microphone is shut more firmly, for the whole call. On the first call the app asks what the other person hears and corrects itself.
- Contacts: each person once, with where they are saved (phone, SIM, Google…). Page for duplicates, copy of all Google contacts to the phone, sorting by first or last name, sharp pictures.
- Hold a contact to select, share, delete, edit, merge or star.
- "Often called": remove somebody or hide the list. Three tile sizes.
- Glass and buttons answer as soon as the finger lands. On the bar the drop comes under the finger and the pages follow it live.
- Dead mode is now offline mode. The Shizuku widget is one button: it checks, and opens Shizuku when it is stopped. Its reminder always opens a clear page.
- New Accessibility page with a simple display in one touch. Blocked numbers, voicemail and duplicates within reach in the settings.
- Hardware keyboard, mouse and right click; contrast and animations follow Android's settings.

## 1.2.0

À installer par-dessus la 1.1.2, sans rien perdre / Installs over 1.1.2 and keeps everything.

**Français**

- Les écrans glissent sous le doigt, et la goutte de verre de la barre les suit, s'étire et se pose. On peut aussi la tirer directement.
- Réglages refaits : protection, mode mort, enregistrement et résumé IA s'allument d'un geste, en couleur. Le menu « Plus » s'appelle « Réglages ».
- Mode mort : refuse tous les appels sans un bruit, pour une durée au choix, avec ou sans SMS, en laissant passer favoris ou contacts si vous le voulez. Les urgences passent toujours.
- Quinze widgets : panneau de huit boutons, mode mort, test Shizuku, clavier complet, favoris, une personne, derniers appels, manqués, protection, dernier résumé, rappels, ma semaine… Couleur et opacité au choix.
- Personnaliser : huit styles complets, douze couleurs et la vôtre, fonds, polices, coins, espacement, forme des portraits, touches du clavier, barre, écran d'appel (votre image, scènes, boutons, réponse pour gaucher) et six icônes d'application.
- Nouvelles icônes partout.
- Deux boutons de plus dans les réglages rapides : mode mort et Shizuku.
- Glisser une ligne pour appeler ou écrire devient un choix, dans Personnaliser → Listes.
- Toucher de nouveau un onglet remonte en haut de sa liste.
- Corrigé : écran noir pendant un instant à l'arrivée d'un appel.

**English**

- Screens slide under the finger, and the drop of glass in the bar follows them, stretches and settles. You can also drag it directly.
- New settings: protection, dead mode, recording and AI summary switch on with one touch, in colour. The "More" menu is now called "Settings".
- Dead mode: refuses every call without a sound, for as long as you choose, with or without a text message, letting favourites or contacts through if you wish. Emergency services always get through.
- Fifteen widgets: panel of eight buttons, dead mode, Shizuku check, full keypad, favourites, one person, last calls, missed, protection, last summary, reminders, my week… with your own colour and opacity.
- Personalise: eight complete styles, twelve colours and your own, backgrounds, typefaces, corners, spacing, portrait shapes, keypad keys, bar, call screen (your picture, scenes, buttons, left-handed answer) and six app icons.
- New icons everywhere.
- Two more quick-settings tiles: dead mode and Shizuku.
- Swiping a row to call or write is now a choice, in Personalise → Lists.
- Touching a tab again goes back to the top of its list.
- Fixed: a black screen for an instant when a call arrived.

## 1.1.2

À installer par-dessus la 1.1.1, sans rien perdre / Installs over 1.1.1 and keeps everything.

**Français**

- Résumé par IA : il part tout seul quand vous raccrochez et s'affiche en moins de 1 min 30, avec Gemini par défaut. Il suffit de coller sa clé ; l'appli la vérifie. En cas de refus, elle dit pourquoi et propose de réessayer.
- Contacts : ils s'enregistrent là où le téléphone range les siens. Fini les choix de compte. Une page « Importer et exporter » reprend les contacts de tous les comptes Google et sort tout dans un fichier `.vcf`.
- Assistant qui répond, réécrit : l'appel reste muet jusqu'au bouton « Écouter », tout est vérifié avant de décrocher, et l'appel vous est rendu si quelque chose manque. Toujours expérimental : cela dépend du téléphone.
- « Tout autoriser avec Shizuku » : un bouton accorde ce qui manque, dont les paramètres restreints, le démarrage automatique et l'affichage sur l'écran verrouillé de Xiaomi.
- Santé de l'appli : étapes adaptées à la marque et au modèle.
- Rapport de test complet, sans numéro ni clé, dans Plus → Tests.

**English**

- AI summary: it leaves by itself when you hang up and shows within 1 min 30, with Gemini by default. Paste your key, the app checks it. When it is refused, the app says why and offers to try again.
- Contacts are saved where the phone keeps its own. No more account choices. An "Import and export" page brings in the contacts of every Google account and writes everything to a `.vcf` file.
- The assistant that answers was rewritten: the call stays silent until you press "Listen", everything is checked before answering, and the call is handed back when something is missing. Still experimental: it depends on the phone.
- "Set everything up with Shizuku": one button grants what is missing, including restricted settings and Xiaomi's autostart and lock-screen display.
- App health: steps for each brand and model.
- Full test report, without numbers or keys, in More → Tests.

## 1.1.1

À installer à la place de la 1.1.0 / Replaces 1.1.0.

**Français**

- Corrigé : l'appli s'arrêtait quand le clavier plein écran redescendait, ou quand on le tirait à peine avant de le lâcher.

**English**

- Fixed: the app stopped when the full-screen keypad came back down, or when it was pulled a little and let go.

## 1.1.0

À installer par-dessus la 1.0.1, sans rien perdre / Installs over 1.0.1 and keeps everything.

**Français**

- L'appli s'appelle maintenant **Téléphone**. Le fichier à télécharger est `telephone-1.1.0.apk`.
- Verre liquide : une vraie lentille aux bords courbés, avec reflets et couleurs séparées (Android 13 et plus récent). Quatre niveaux dans Apparence.
- Clavier : bouton vert, touches plus grandes, et plein écran en le tirant vers le haut.
- Appel entrant : glisser pour répondre, petits boutons Refuser, Message et Me rappeler, avec vos propres durées. Photo du contact en plein écran.
- Contacts : nouvelle liste, photos, ajout rapide, synchronisation Google, import et export `.vcf`.
- Antispam : listes publiques à activer ou à couper, mises à jour chaque jour, raison affichée pour chaque appel filtré.
- Sonneries par contact, par catégorie et par SIM, volume progressif, vibrations.
- Messages rapides à personnaliser. Rappels à l'heure exacte, gardés après un redémarrage, oubliés si vous avez joint la personne.
- Shizuku : test complet, vérification après chaque redémarrage, rappel avec un bouton Tester.
- Appels Wi-Fi et menus de la SIM : chemins adaptés à chaque marque, réglage direct avec Shizuku.
- Dossier d'enregistrement au choix.
- Résumé des appels enregistrés avec votre clé Gemini, Groq ou Cloudflare.
- Assistant qui décroche, demande la raison de l'appel et écrit tout en direct (expérimental, avec Shizuku).
- Tarif des numéros spéciaux français avant l'appel, page de tests, recherche dans les réglages, accueil en sept étapes.
- Corrigé : un geste rapide pouvait laisser le curseur « Glisser pour répondre » bloqué à mi-chemin.

**English**

- The app is now called **Phone** ("Téléphone" in French). The file to download is `telephone-1.1.0.apk`.
- Liquid glass: a real lens with curved edges, light and split colours (Android 13 and later). Four levels in Appearance.
- Keypad: green button, larger keys, full screen by pulling it up.
- Incoming call: slide to answer, small Decline, Message and Remind me buttons with your own delays. Contact photo on the whole screen.
- Contacts: new list, photos, quick saving, Google sync, `.vcf` import and export.
- Spam filter: public lists you switch on or off, updated every day, with the reason for every filtered call.
- Ringtones by contact, category and SIM, rising volume, vibration patterns.
- Your own quick messages. Reminders on time, kept after a restart, dropped once you reached the person.
- Shizuku: full test, check after each restart, reminder with a Test button.
- Wi-Fi calling and SIM menus: paths for each brand, direct switch with Shizuku.
- Choice of the recording folder.
- Summaries of recorded calls with your own Gemini, Groq or Cloudflare key.
- Assistant that answers, asks why people call and writes it down live (experimental, needs Shizuku).
- Price of French special numbers before calling, test page, settings search, seven-step welcome.
- Fixed: a quick swipe could leave "Slide to answer" stuck half-way.

## 1.0.1

À installer à la place de la 1.0.0 / Replaces 1.0.0.

**Français**

- Corrigé : un message d'Android repassait en boucle dans l'appli et vidait la batterie. Il effaçait aussi la notification d'appel manqué.
- Corrigé : un contact enregistré en +33 est reconnu quand l'appel arrive en 06, et l'inverse, même à l'étranger.
- Corrigé : la bannière d'appel ne recouvre plus l'écran d'appel quand le téléphone est verrouillé.
- Corrigé : liste écrasée quand le téléphone est tenu en largeur, textes qui se chevauchaient sur les petits écrans.
- Nouveau : mode poche, bouton « Coller le numéro copié », vibration en décrochant et en raccrochant.

**English**

- Fixed: an Android message kept looping through the app and drained the battery. It also removed the missed-call notification.
- Fixed: a contact saved as +33 is recognised when the call comes in as 06, and the other way round, even abroad.
- Fixed: the call banner no longer covers the call screen when the phone is locked.
- Fixed: squeezed list when the phone is held sideways, overlapping words on small screens.
- New: pocket mode, a "paste copied number" button, a vibration when answering and hanging up.

## 1.0.0

Première version / First version.

**Français**

- Liste d'appels avec clavier ancré, recherche par lettres, double SIM, sélection multiple.
- Écran d'appel complet : glisser pour répondre, double appel, conférence, clavier, Bluetooth, note, enregistrement.
- Petite fenêtre (PiP) ou bulle par-dessus les autres applis pendant l'appel.
- Contacts : fiche, création, modification, favoris, numérotation rapide, actions WhatsApp, Signal et Telegram.
- Protection : préfixes de démarchage de l'Arcep, règles, listes, heures calmes, historique et raisons.
- Enregistrement des deux voix avec Shizuku ou le débogage sans fil, sans root. Repli sur le micro.
- Widgets, raccourcis, tuiles de réglages rapides, sauvegarde, 7 langues, thèmes, taille du texte, tablettes.

**English**

- Call list with a docked keypad, letter search, dual SIM and multiple selection.
- Full call screen: slide to answer, second call, conference, keypad, Bluetooth, note, recording.
- Picture-in-picture or bubble over other apps during a call.
- Contacts: page, creation, edition, favourites, speed dial, WhatsApp, Signal and Telegram actions.
- Protection: French cold-call prefixes, rules, lists, quiet hours, history with reasons.
- Recording of both sides through Shizuku or wireless debugging, without root. Microphone fallback.
- Widgets, shortcuts, quick settings tiles, backup, 7 languages, themes, text zoom, tablets.
