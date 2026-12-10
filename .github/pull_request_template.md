<!-- Title: Conventional Commits in English (e.g. "feat(db): add places migration"). It becomes the squash commit on main. -->

## Changes

<!-- What changed and why. Link related decision records (docs/decisions) -->
<!-- Bug fix: add "Closes #<issue>" and the test that reproduces the bug (docs/qa/defect-report.md) -->

## Verification

<!-- Tests and commands you ran; for UI, screenshots at mobile (390x844) and desktop (1280x800) -->

- [ ] `./mvnw verify` passes (if the API changed)
- [ ] `npm run format:check && npm run lint && npm run typecheck && npm run build` passes (if the web changed)

## Operational impact

<!-- DB migrations, settings and secrets, deploy order, how to roll back. "None" if none -->
