# Cinq Пять

French, Russian or both, a little every day, for Android. Native Kotlin and Jetpack Compose.

Signed in, every lesson is written for you by Gemini: a scene in which something happens, one pattern to notice in it, a few exercises, then a bigger piece of writing or speaking that gets hints and an honest mark. Some days it's a real article instead. Without an account there's a built-in course of short chapters.

## Run it

Needs JDK 17+ and the Android SDK (path in `local.properties`).

    ./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
    ./gradlew installDebug        # onto a connected phone
    ./gradlew testDebugUnitTest   # also draws every screen to app/build/shots

The build files, app id and signing setup are the ones AI Studio made, so it can still build the app there. Release builds need its upload key.

## Firebase

Sign-in, Firestore, App Check and Gemini all go through the existing Firebase project. A build without its config runs fine but has no sign-in. To build with it on your own machine:

1. Download `google-services.json` for `com.aistudio.slovomot.kqzrmp` from the Firebase console into `app/`. Git ignores it.
2. Add your debug key's SHA-1 (`./gradlew signingReport`) to the Android app there, or Google sign-in will refuse the build.
3. Run the app once, find the App Check debug token in logcat, and register it under App Check.

`firestore.rules` is unchanged. `Records.kt` fits progress into the collections it allows: phrases and hard items are `reviewCards`, lessons and finished chapters are `lessons`, study days are `reviewSessions`. Ids start with `cinq_`, so lessons and cards from Slovo & Mot are left alone.

Listening uses the phone's text-to-speech and speaking uses its speech recogniser, which may send audio to its provider (usually Google). Signed in, the speaking at the end of a lesson is recorded and sent to Gemini, which marks what was said and how it sounded; the app keeps the words it heard, not the recording. Without a recogniser you compare yourself with the model and judge your own attempt.

## How it adapts

The app decides what comes next and how hard it is. Gemini writes it.

- **Level:** levels already set in Slovo & Mot are used at the first sign-in; otherwise twelve questions find a starting point. Every answer moves them, and You has "Make it easier" and "Make it harder".
- **Six skills:** reading, listening, speaking and writing are what you can do; grammar and vocabulary are what you know. An exercise counts towards one of each. Whichever has been left out this week, or is behind, comes next.
- **Checklist:** the built-in chapters double as a hidden list of grammar for each level. A lesson teaches the next item, and it's only ticked off at 60 out of 100 or more.
- **Your instructions** win over Gemini's own plan, which it rewrites after each lesson and which stays hidden.
- **Review:** only what you missed, nearly missed or needed a hint for, hardest first, in a new sentence where one has been written. At most a fifth of a lesson, or as much as you like under Review.
- **Reminders** come in three kinds (streak, progress, next story). The app leans towards the kind that brings you back. That never touches lessons, marks or levels.
- **Ahead of time:** three lessons per language wait on the phone, so most of it works offline. Marking needs a connection; without one you compare with a model answer.

`Written.kt` has the request for a lesson and the checks it must pass, `Run.kt` what a sitting is made of and what answers change, `Cloud.kt` the talking, `Engine.kt` the built-in course.

Only `gemini-4-hydrogen` is used. The smaller model Slovo & Mot falls back to made up Russian words. The free tier allows 20 requests a day: a lesson takes one, its hints and mark two more.

## Real texts

`Real.kt` reads the feeds of Global Voices (CC BY 3.0) and Vikidia (CC BY-SA 3.0). The text is shown as published, with its author, licence and link. Gemini only adds word meanings, questions and explanations, and anything it "quotes" that isn't in the text is thrown away. You read alone first, then see what you were missing. Articles stay on the phone and out of the backup.

RFI and Radio Svoboda are links to their own pages, because their terms don't allow more.

## Russian stress

`assets/stress.txt` holds 588,000 Russian word forms from OpenRussian.org (CC BY-SA 4.0, see `licenses/`), made by `tools/stress.py`. The app marks stress from this list, never from the AI, and leaves a word unmarked when it isn't sure. The same list sends lessons with invented words back to be corrected.

## Adding built-in chapters

Edit `app/src/main/assets/courses/fr.txt` or `ru.txt`, in level order:

    ## id | A1 | picture | Title
    ? One-line hook
    = Idea title | Explanation | Before > [After] | English        (2 or 3)
    - A phrase with its [key] word | English                       (5)
    @ A: A line of dialogue | English                              (4 to 6)
    Q Question? | Right answer | Wrong | Wrong                      (1 or 2; the second is asked on a re-read)
    ! write | Prompt | Model answer                                (optional; `speak` or `write`)

`[brackets]` mark what to highlight, and what gets blanked out in exercises. In `[right/wrong/wrong]`, the extra forms become the choices for the gap. In Russian, put an apostrophe after the stressed vowel: `приве'т`. Picture names are in `Pictures.kt`. The tests check the format, and that every Russian word has its stress marked once. Phrase progress is stored by chapter id and position, so add new chapters rather than reordering phrases.

## Fonts

Literata and Onest, both under the SIL Open Font License (see `licenses/`).
