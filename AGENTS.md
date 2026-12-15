# non-empty — Project Agent Context

Scala 3 lib: non-empty collections `NonEmptyVec[+A]` + `NonEmptySet[A]`, final classes wrapping `Vector` / `Set`, full
API as members w/ best result type. Zero deps beyond Scala std lib. Upper libs (Sky, SEA) integrate natively; JSON /
schema / DB givens live there, never here. MIT, open source later.

Repo: github.com/magaransoft/non-empty. Lives at `architecturally-incredible/utils/non-empty/` (`utils/` = plain
folder grouping AI-arch utility libs, not repo).

## State

0.1.0 = first release (#3): both types + specs (#1). `CHANGELOG.md` = one entry per published version.
`.github/workflows/`: `ci.yml` (tests, PRs to `main`,
skips drafts), `publish-snapshot.yml` / `publish-release.yml` (on merge, by tag; release also by dispatch). Pushing
workflow files needs a token w/ workflow permission (Dev Sandbox app lacks it).

Build + publish mirror SEA (`../../sea/`): sbt 2.0.8, Scala 3.9.0, `-release 21`, GitHub Packages, sbt-release, semver
pre-1.0. Coordinates `com.magaran:non-empty_3`, pkg `com.magaran.nonempty`.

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
