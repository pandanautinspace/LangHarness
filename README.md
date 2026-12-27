# Cinq Пять

A five-minute lesson a day in French, Russian or both, for Android. Native Kotlin and Jetpack Compose. It works without an account. Signing in with Google adds lessons written around your own mistakes, and backs up your progress.

Each lesson takes one idea the way Imprint does (a picture, a hook, a sentence that changes when you tap) and then has you read, listen, speak and write with it.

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

`firestore.rules` is unchanged. `Records.kt` fits progress into the collections it allows: phrases are `reviewCards`, chapters are `lessons`, study days are `reviewSessions`. Ids start with `cinq_`, so lessons and cards from Slovo & Mot are left alone.

Listening uses the phone's text-to-speech and speaking uses its speech recogniser, which may send audio to its provider (usually Google). Without a recogniser you compare yourself with the model and judge your own attempt.

## How it adapts

- **Placement:** twelve questions that get harder when you're right and easier when you're not. It gives each skill its own starting level, up to C1 in French and B2 in Russian.
- **Grew up speaking it:** choose this in the Russian level check. Listening and speaking start high, chapters follow your written grammar, spelling is marked strictly, and a separate track (`ru-home.txt`) covers what you can't hear.
- **Skill ratings:** reading, listening, speaking and writing each move after every answer. The weakest gets the most practice, and the average picks the next chapter.
- **Exercise difficulty:** a phrase goes from recognising, to filling a gap, to producing it whole.
- **Spaced review:** each phrase has its own interval, which grows with success and shrinks after a miss. Heavy backlogs become a review-only lesson.
- **Pace:** estimates scale to your real speed. If you're running long, spare exercises are dropped; if you're consistently slower, a chapter is split over two days.

- **Your own chapters:** when you're signed in, the app keeps what you got wrong and what you answered instead. After a lesson, Gemini turns those mistakes into a short note, which you can edit under You, and a new chapter. About every third lesson uses one, and they fill in when the built-in course has nothing left at your level. Getting a phrase right clears its mistake.

All but the last is in `Engine.kt`, which has no Android code in it. `Personal.kt` holds the request to Gemini and the checks its chapters must pass; `Cloud.kt` does the talking. Gemini decides what a chapter is about, never when you review or how hard it gets: its chapters count half towards your ratings and are never used in the level check. A Russian stress mark it writes is shown only if the built-in course has the same word stressed the same way.

## Adding chapters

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
