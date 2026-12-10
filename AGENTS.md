# Agent notes

Before you change code, read `docs/Dev reference.md` and `docs/Architecture.md`.

- Toolchain: run `source scripts/env.sh`. It must succeed before any `./gradlew` command.
- Check: `./gradlew testDebugUnitTest lintDebug assembleDebug` must pass.
- After each work session, add an entry at the top of `docs/Build Log.md`.
- Record big choices as ADRs in `docs/Decisions.md`.
- Add a test before each new parser phrase, then update `docs/Parsing rules.md`.
