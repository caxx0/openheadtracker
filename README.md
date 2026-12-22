# OpenHeadTracker

OpenHeadTracker est une application Android qui utilise la caméra frontale pour suivre la rotation de la tête et envoyer les données directement à OpenTrack sous Linux.

## Fonctionnalités

- Application écrite en Kotlin avec Gradle.
- Aperçu de la caméra frontale avec CameraX.
- Détection du visage avec ML Kit, optimisée pour les appareils anciens.
- Calibration de la position neutre.
- Inversion configurable de Yaw, Pitch et Roll.
- Envoi UDP vers OpenTrack sur le réseau local.
- Position X/Y/Z approximative facultative, désactivée par défaut.

## Prérequis

- Android 6.0 ou supérieur, avec une caméra frontale.
- JDK 17 ou supérieur et Android SDK 35 pour compiler sous Linux.
- Un PC Linux avec OpenTrack.
- Le téléphone et le PC sur le même réseau local.

## Configuration d’OpenTrack

1. Dans OpenTrack, sélectionne **Input → UDP over network**.
2. Ouvre les réglages de cette entrée et choisis un port, par exemple **4242**.
3. Choisis le protocole de sortie adapté à ton jeu.
4. Autorise le port UDP choisi dans le pare-feu Linux, puis démarre OpenTrack.

Si la sortie d’OpenTrack utilise également UDP, configure un port différent pour l’entrée et la sortie.

## Compilation et installation

Avec Android Studio, ouvres le projet et lance la configuration `app`. En ligne de commande :

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Utilisation

1. Ouvre l’application et entre l’adresse IPv4 du PC Linux et le port UDP configuré dans OpenTrack.
2. Appuie sur **Démarrer** et accepte l’accès à la caméra.
3. Place le téléphone de façon fixe et garde ton visage bien éclairé dans le champ de la caméra.
4. Regarde l’écran puis appuie sur **Calibrer** pour définir la position neutre.
5. Si un axe va dans le mauvais sens, active sa case **Inverser**.

La position X/Y/Z est seulement une estimation basée sur la taille du visage. Laisse **Envoyer la position approximative** désactivé si tu veux uniquement les rotations.

## Protocole UDP

Chaque paquet fait 48 octets et contient six doubles little-endian dans cet ordre :

1. X, en centimètres
2. Y, en centimètres
3. Z, en centimètres
4. Yaw, en degrés
5. Pitch, en degrés
6. Roll, en degrés

## Tests

```bash
./gradlew testDebugUnitTest
```
