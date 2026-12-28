# F-Droid

**Pas avant le 27 juin 2027.** F-Droid demande six mois de développement public, et ce dépôt est
public depuis le 27 décembre 2026. Une exception existe pour une appli qui prouve qu'elle a des
utilisateurs. / Not before 27 June 2027: F-Droid asks for six months of public development.

Aucune fonction n'est à retirer. L'IA facultative vaut l'étiquette « NonFreeNet », pas un refus.

Prêt / ready :
- licence GPL-3.0-or-later, aucune bibliothèque non libre, aucun service Google ;
- `fastlane/metadata/android` : textes, images, nouveautés par `versionCode` ;
- `versionCode` écrit dans `app/build.gradle.kts` (1.5.0 → 10500), à augmenter à chaque version ;
- la recette : `io.github.joynix28.phone.yml`.

À régler le moment venu / to settle then :
- ce dépôt a des identifiants SHA-256 (64 caractères). Si les outils de F-Droid n'acceptent que ceux
  de 40, il faudra un miroir SHA-1, sur GitLab par exemple ;
- F-Droid signe avec sa propre clé : sa version ne s'installe pas par-dessus celle de GitHub, sauf si
  la compilation devient reproductible à l'octet près ;
- la bêta reste sur GitHub : ses voix sont téléchargées et n'ont pas de licence claire.

Étapes / steps : compte GitLab, fork de `fdroid/fdroiddata`, branche `io.github.joynix28.phone`,
copier la recette dans `metadata/`, laisser tourner les vérifications, ouvrir la demande de fusion.
