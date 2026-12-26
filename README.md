# Mark Scheme

Offline exam-prep Android app. Free, public, no account, no ads, no Google Play.

Download the newest APK from the releases page: pick the file named `markscheme-arm64-<code>.apk` (64-bit phones) or `markscheme-arm32-<code>.apk` (older 32-bit phones). Install it like any APK.

## What is inside

- **Physics classified preloaded**: the Kipling Edexcel Physics classified book, full 265-page question bank extracted into 17 topics and 184 questions (Density, Distance-Time Graphs, Velocity-Time Graphs, Forces & Newton's second law, Deformation of Solids, Moments, Momentum, Pressure, Work Energy & Power, States of Matter, Heat Transfer, Heat Calculations, Electrostatics, Current Electricity, Atomic Physics, Waves, Mechanics) with worked answers and mark scheme points. Ready on first run.
- **Sources library**: import PDF, EPUB, TXT, photos (on-device text recognition) and pasted notes or question banks. Auto-splits into lessons, tags the subject, searches everything. Red/bold/must-mention lines and bullet mark schemes become marking points. Arabic text is normalised (diacritics, alef/ya/taa marbuta) for search and grading.
- **Grading engine**: type or pick an answer and it is marked like an examiner against the mark scheme: marks, points credited, points missed, model answer beside yours, keyword and synonym matching, partial credit.
- **FSRS study engine**: missed points become flashcards scheduled with FSRS-4.5. An exam-date planner counts back from your exam dates (religion 14 Jan, Arabic 16 Jan, social 17 Jan, Mock 1 20-27 Jan) and rebuilds today's plan every day if you skip. Weak-topic heatmap, streak, daily goal, 10-minute drill.
- **Mock exams**: timer, marks per question, paper first then mark scheme, auto-marking for MCQ, marking-point self-mark for written answers, total, predicted grade, time per question, revise list, exam date list.
- **AI tutor (offline)**: local retrieval engine over every indexed lesson and mark scheme. Answers questions with the source lesson and mark scheme points, looks up worked answers, generates quizzes and exam-style questions with random numbers, and explains answers. Plus an **Ask Pally** button that opens WhatsApp with the question ready to send to Pally.
- **Smart AI (online, v1.1)**: a real online examiner AI (free, keyless Pollinations endpoint) that reads the question with the matching classified passages injected as context and answers with equations, substitutions, units and mark points. Ask anything, **Explain simpler**, **AI quiz** (writes 3 new exam-style questions on the picked topic), **AI explain** on any question, and **AI: why did I lose marks?**

  on a graded answer. Free endpoint limits: one request at a time and at least 45 s apart, 100 a day; the app shows a live cooldown countdown and remaining questions. You can turn Smart AI on or off in Settings and on the Tutor screen; when it is off, offline, over the limit or the endpoint is busy, the answer falls back automatically to the offline tutor with a short note saying why. Nothing is sent until you tap a button.
- **Summary PDFs**: dark, Arabic-first cards with ayah-style quote boxes, saved to Downloads/Study and shareable to WhatsApp.
- **Reading**: dark theme, serif, bold, high contrast, adjustable text size, read aloud (TTS, Arabic and English), RTL Arabic support, backup export/import, optional daily revision reminder, 100% offline.

## Building

GitHub Actions builds on every push to main (`.github/workflows/build.yml`), signs every build with the permanent key in `ci/debug.keystore` (alias `androiddebugkey`, password `android`), logs the certificate SHA-256 and publishes the APKs on the `latest` release.
