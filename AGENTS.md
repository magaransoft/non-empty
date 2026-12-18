# non-empty — Project Agent Context

Scala 3 lib: non-empty collections `NonEmptyVec[+A]` + `NonEmptySet[A]`, final classes wrapping `Vector` / `Set`, full
API as members w/ best result type. Zero deps beyond Scala std lib. Upper libs (Sky, SEA) integrate natively; JSON /
schema / DB givens live there, never here. MIT, open source: public repo, on Maven Central from 0.1.1.

Repo: github.com/magaransoft/non-empty. Lives at `architecturally-incredible/utils/non-empty/` (`utils/` = plain
folder grouping AI-arch utility libs, not repo).

## State

0.1.0 = first release (#3): both types + specs (#1), GitHub Packages only. Maven Central from 0.1.1 (#5).
`CHANGELOG.md` = one entry per published version. `.github/workflows/`: `ci.yml` only (tests, PRs to `main`, skips
drafts); no CI publish. Pushing workflow files needs a token w/ workflow permission (Dev Sandbox app lacks it).

Build mirrors SEA (`../../sea/`): sbt 2.0.8, Scala 3.9.0, `-release 21`, sbt-release, semver pre-1.0. Publish mirrors
svalidator: Maven Central, signed. Coordinates `com.magaran:non-empty_3`, pkg `com.magaran.nonempty`.

## Release

Cut on owner word, owner present (keyring unlock + gpg pinentry). sbt-release prompts (versions, push) → interactive
terminal. Agent preps first, own commits, org order: README bump → doc audit → CHANGELOG.

1. `sbt shutdown` in repo. sbt 2 runner = thin client: live server keeps env it started w/ → `release-flow`'s
   `SONATYPE_USER` / `SONATYPE_PASS` never reach it → `sonaUpload` fails after tag. Probed 2026-12-18.
2. `release-flow` (owner workstation wrapper: creds from keyring → env → `sbt release`; global
   `~/.config/sbt/2/credentials.sbt` reads env). Steps: `testFull` → release commit + tag → `publishSigned` (key =
   `pgpSigningKey`, into `target/sona-staging`) → `sonaUpload` (bundle → Central Portal, user-managed) → next snapshot →
   push.
3. `sbt shutdown` again: server would keep creds in env.
4. Central Portal (central.sonatype.com → Deployments): validated → owner presses Publish. Never `sonaRelease` (=
   publishes w/o approval).

Snapshot version: `publishSigned` → Central snapshot repo. `consumer-check` never published (`publish / skip`;
sbt-pgp honors it).

## Map

- `src/main/scala/com/magaran/nonempty/` — `NonEmptyVec.scala`, `NonEmptySet.scala`: final class (every member,
  parent = `NonEmptyIterableOnce` only) + companion (constructors, `CanEqual`, `flatten` / `transpose` extensions,
  `WithFilter`). `NonEmptyIterableOnce.scala`: abstract class over both, `IterableOnce` (std takes ours) + `inline`
  refusals of std's deprecated `IterableOnce` extensions (`isEmpty`, ...); one signature takes either kind.
- `src/test/scala/com/magaran/nonempty/` — `NonEmptyVecSpec` / `NonEmptySetSpec` (behavior vs std, result types
  ascribed, un-ascribed `val`s checked by assignment, serialization round trip); `ApiCompletenessSpec` + `ApiSurface`
  macro (std API vs members + companion extensions, exclusions w/ reasons, refusals); `TypeBoundariesSpec` (removed +
  refused methods, no conversion, `flatMap` to non-collection: message pins + controls).
- `consumer-check/` — unpublished sbt project: app-shaped usage, compiled as main under full app scalac set.

## Gate

- Devshell: flake + direnv; non-interactive → `direnv exec . <cmd>`.
- Format: `nix-shell -p scala-cli --run 'scala-cli fmt --scalafmt-version 3.8.4-RC3 src project consumer-check'` +
  `sbt --client scalafmtSbt` (build.sbt), then `git diff --stat` = only intended.
- Run: `direnv exec . sbt --client "scalafmtCheckAll; scalafmtSbtCheck; compile; testFull"`. NEVER `test` (sbt 2
  `test` incremental → skips suites). Output to file, never `| head`.

## Conventions

- Design rules — final wrapper class, member API + result types, removed + excluded methods, `toX`, construction, no
  `Conversion`, layout traps — [.ai/memories/design.md](.ai/memories/design.md)
- Rejected designs + why + reopen conditions — READ before proposing any design change; don't re-propose a rejected
  option w/o its reopen fact — [.ai/memories/design-history.md](.ai/memories/design-history.md) (Decision register)
- App compiler options — `consumer-check/` + probes compile under full app scalac set — [.ai/memories/app-compiler-options.md](.ai/memories/app-compiler-options.md)
- Toolchain traps — cold load, `build.sbt` project cycle hang, flake files tracked, fmt targets — [.ai/memories/toolchain.md](.ai/memories/toolchain.md)
- Open-source vocabulary — nothing repo ships names internal apps or their domain — [.ai/memories/open-source-vocabulary.md](.ai/memories/open-source-vocabulary.md)
