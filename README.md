# NetYpareo Agenda

Application Android non officielle pour consulter son agenda NetYpareo. Elle lit directement le calendrier iCalendar personnel et affiche les événements qui chevauchent les 30 prochains jours.

## Fonctionnalités

- Synchronisation au démarrage et actualisation manuelle.
- Événements triés par date, avec le prochain événement mis en évidence.
- Filtres **Cours**, **TP**, **Réunions** et **Autres**.
- Prise en charge des fuseaux horaires, des journées entières et des règles de récurrence courantes (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`, `COUNT`, `UNTIL`, `INTERVAL`, `BYDAY`, `BYMONTHDAY`, `BYMONTH`).
- Prise en charge des dates d’exception (`EXDATE`) et des occurrences modifiées ou annulées (`RECURRENCE-ID`).
- Classification automatique à partir du titre, des catégories et de la description. Un événement sans type explicite est classé dans **Autres**.

## Obtenir le lien NetYpareo

1. Connecte-toi au portail NetYpareo de ton établissement.
2. Ouvre ton calendrier ou la gestion des liens utiles.
3. Choisis **iCalendar** ou **Format ICalendar**, selon la version du portail, puis copie le lien de ton planning personnel.
4. Dans l’application, ouvre **Réglages**, colle le lien HTTPS et touche **Enregistrer et synchroniser**.

Le libellé exact des menus dépend de l’installation NetYpareo de ton établissement.

## Confidentialité

- Le lien iCalendar est personnel : toute personne qui le possède peut potentiellement lire ton emploi du temps. Ne le partage pas.
- Seules les URL HTTPS sont acceptées. Le trafic HTTP en clair et les redirections HTTPS vers HTTP sont bloqués.
- Le lien est stocké dans des `EncryptedSharedPreferences` protégées par Android Keystore. La sauvegarde Android de l’application est désactivée.
- L’application contacte directement ton instance NetYpareo. Elle ne contient ni analyse d’audience ni serveur intermédiaire et ne demande jamais ton mot de passe.

## Compilation

Prérequis : JDK 17 et Android SDK 35.

```bash
./gradlew testDebugUnitTest assembleDebug lintDebug
```

L’APK de debug est généré dans `app/build/outputs/apk/debug/app-debug.apk`.

## Intégration continue

Le workflow `.github/workflows/android-ci.yml` s’exécute sur les pull requests vers `main` et sur chaque push vers `main`. Il installe JDK 17 et le SDK Android 35, puis lance les tests unitaires, la génération de l’APK debug et Android Lint.

## Structure

- `IcsParser.kt` : lecture du format iCalendar.
- `CalendarExpander.kt` : récurrences, exceptions et filtrage de la fenêtre de 30 jours.
- `NetYpareoAgendaDataSource` : téléchargement HTTP borné à 5 Mio et gestion des erreurs.
- `EncryptedCalendarUrlStorage` : stockage chiffré du lien.
- `AgendaViewModel.kt` : état et synchronisation.
- `AgendaScreen.kt` : interface Jetpack Compose.

Ce projet n’est pas affilié à NetYpareo ou à son éditeur.
