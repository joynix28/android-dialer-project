# Compiler et publier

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

Pour modifier le code avec un assistant, lisez [AGENTS.md](../AGENTS.md) et les fiches de [.claude/skills](../.claude/skills).
