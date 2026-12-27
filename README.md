# Cinq Пять

A five-minute lesson a day in French, Russian or both, for Android. Native Kotlin and Jetpack Compose. No account, no server, no ads: progress stays on the phone.

Each lesson takes one idea the way Imprint does (a picture, a hook, a sentence that changes when you tap) and then has you read, listen, speak and write with it.

## Run it

Needs JDK 17+ and the Android SDK (path in `local.properties`).

    ./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
    ./gradlew installRelease      # onto a connected phone
    ./gradlew testDebugUnitTest   # also draws every screen to app/build/shots

The release build is signed with the debug key, which is fine for your own phone but not for the Play Store.

Listening uses the phone's text-to-speech and speaking uses its speech recogniser, which may send audio to its provider (usually Google). Without a recogniser you compare yourself with the model and judge your own attempt.

## How it adapts

- **Placement:** twelve questions that get harder when you're right and easier when you're not. It gives each skill its own starting level, up to C1 in French and B2 in Russian.
- **Grew up speaking it:** choose this in the Russian level check. Listening and speaking start high, chapters follow your written grammar, spelling is marked strictly, and a separate track (`ru-home.txt`) covers what you can't hear.
- **Skill ratings:** reading, listening, speaking and writing each move after every answer. The weakest gets the most practice, and the average picks the next chapter.
- **Exercise difficulty:** a phrase goes from recognising, to filling a gap, to producing it whole.
- **Spaced review:** each phrase has its own interval, which grows with success and shrinks after a miss. Heavy backlogs become a review-only lesson.
- **Pace:** estimates scale to your real speed. If you're running long, spare exercises are dropped; if you're consistently slower, a chapter is split over two days.

All of this is in `Engine.kt`, which has no Android code in it.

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
