const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function skillMap(val = 50) {
  return {
    reading: val,
    writing: val,
    speaking: val,
    listening: val,
    grammar: val,
    vocabulary: val,
  };
}

function validUserProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Alice",
    activeLanguage: "ru",
    dailyGoalMinutes: 15,
    showTransliteration: true,
    showStressMarks: true,
    interests: ["Café & Food", "Cinema"],
    streakCount: 0,
    longestStreak: 0,
    totalLessonsCompleted: 0,
    totalReviewsCompleted: 0,
    lastCompletedDateKey: "",
    russianLevels: skillMap(60),
    frenchLevels: skillMap(180),
    onboardingDone: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, ts)));
  await assertFails(db.collection("users").doc(ALICE_UID).collection("lessons").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("reviewCards").get());
});

test("Owner can create, read, and update profile while cross-user and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ activeLanguage: "fr", updatedAt: new Date(Date.now() - 1000) }));

  // Shadow update with ghost field rejected
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ isAdmin: true, updatedAt: new Date(Date.now() - 1000) }));

  // Future timestamp rejected
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ activeLanguage: "fr", updatedAt: new Date(Date.now() + 60000) }));

  // Immutable createdAt mutation rejected
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ createdAt: new Date(Date.now() - 500), updatedAt: new Date(Date.now() - 500) }));

  // Valid partial update succeeds including self-evolving AI strategy & gamification fields
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({
    activeLanguage: "fr",
    dailyGoalMinutes: 20,
    russianLevels: skillMap(90),
    aiStrategySummary: "Focus on spoken dialogues and verb aspect contrasts.",
    aiPromptDirectives: "Use short everyday dialogues; drill imperfective vs perfective pairs.",
    aiEncouragement: "Three days in a row—your ear for French liaisons is clicking!",
    recommendedFocusSkill: "speaking",
    strategyVersion: 2,
    xpTotal: 420,
    activeDateKeys: ["2026-12-26", "2026-12-27"],
    reminderEnabled: true,
    reminderHour: 19,
    updatedAt: new Date(Date.now() - 1000),
  }));
});

test("Daily lessons enforce ownership, schema, terminal state locking, and list queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  const lessonPayload = {
    userId: ALICE_UID,
    language: "ru",
    dateKey: "2026-12-27",
    topicTitle: "Ordering Tea in St. Petersburg",
    topicSummary: "Practice polite cafe requests with genitive endings.",
    targetCefrSummary: "R: A2 • L: A1 • W: A1 • S: A1",
    focusSkills: ["listening", "speaking"],
    estimatedMinutes: 15,
    status: "generated",
    completedSections: [],
    readingPassage: { title: "Чайная", text: "Здравствуйте!", transliteration: "Zdravstvuyte!", translation: "Hello!" },
    listeningExercise: { title: "Заказ", script: "Один чай, пожалуйста.", transliteration: "Odin chay, pozhaluysta." },
    grammarFocus: { conceptTitle: "Genitive case", explanation: "Used after numbers and quantities." },
    writingPrompt: { instruction: "Order tea and pastry.", targetLevel: "A1" },
    speakingPrompt: { instruction: "Say the order aloud.", targetPhrase: "Один чай, пожалуйста." },
    challengingItems: [{ term: "пожалуйста", meaning: "please" }],
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lessons").doc("ru_2026-12-27").set(lessonPayload));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lessons").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("lessons").get());

  // Cannot include @DocumentId `id`
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("lessons").doc("ru_extra").set({
    ...lessonPayload,
    id: "ru_extra",
  }));

  // Complete lesson
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lessons").doc("ru_2026-12-27").update({
    status: "completed",
    completedSections: ["reading", "listening", "grammar", "writing", "speaking"],
    writingScore: 84,
    speakingScore: 78,
    overallScore: 85,
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Cannot revert completed lesson back to generated
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("lessons").doc("ru_2026-12-27").update({
    status: "generated",
    updatedAt: new Date(Date.now() - 500),
  }));
});

test("ReviewCards and ReviewSessions enforce SM-2 bounds and user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  const card = {
    userId: ALICE_UID,
    language: "fr",
    cardType: "grammar",
    skillType: "grammar",
    term: "au / à la / aux",
    transliteration: "",
    meaning: "Contractions of à with definite articles",
    exampleSentence: "Je vais au marché.",
    grammarNote: "à + le = au, à + les = aux",
    sourceLessonId: "fr_2026-12-27",
    sourceTopic: "Sunday Market in Lyon",
    easeFactor: 2.5,
    intervalDays: 1,
    repetitions: 0,
    lapses: 0,
    dueAtMillis: Date.now(),
    lastRating: "new",
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("reviewCards").doc("card_1").set(card));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("reviewCards").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("reviewCards").doc("card_1").get());

  // Ease factor below 1.3 rejected
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("reviewCards").doc("card_1").update({
    easeFactor: 0.9,
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Valid SM-2 reschedule update
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("reviewCards").doc("card_1").update({
    easeFactor: 2.6,
    intervalDays: 6,
    repetitions: 2,
    lapses: 0,
    dueAtMillis: Date.now() + 86400000 * 6,
    lastRating: "good",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Review session create succeeds, update denied
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("reviewSessions").doc("sess_1").set({
    userId: ALICE_UID,
    language: "fr",
    dateKey: "2026-12-27",
    totalQuestions: 5,
    correctCount: 4,
    cardIdsReviewed: ["card_1"],
    accuracyPercent: 80,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("reviewSessions").doc("sess_1").update({
    correctCount: 5,
    updatedAt: new Date(Date.now() - 1000),
  }));
});
