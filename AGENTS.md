# non-empty — Project Agent Context

Scala 3 lib: non-empty collections `NonEmptyVec[+A]` + `NonEmptySet[A]`, opaque over `Vector` / `Set`, full API as
extensions w/ best result type. Zero deps beyond Scala std lib. Upper libs (Sky, SEA) integrate natively; JSON /
schema / DB givens live there, never here. MIT, open source later.

Repo: github.com/magaransoft/non-empty. Lives at `architecturally-incredible/utils/non-empty/` (`utils/` = plain
folder grouping AI-arch utility libs, not repo).

## State

Design settled 2026-12-10; no code yet. 0.1.0 = #1: both types, build, completeness test.

Build + publish mirror SEA (`../../sea/`): sbt 2.0.8, Scala 3.9.0, `-release 21`, GitHub Packages, sbt-release, semver
pre-1.0. Coordinates `com.magaran:non-empty_3`, pkg `com.magaran.nonempty`.

## Conventions

- Design rules — opaque w/o bound, extension API + result types, removed methods, `toX`, construction, no
  `Conversion`, layout traps — [.ai/memories/design.md](.ai/memories/design.md)
- App compiler options — probes + consumer-shaped checks compile under full app scalac set — [.ai/memories/app-compiler-options.md](.ai/memories/app-compiler-options.md)
- Open-source vocabulary — nothing repo ships names internal apps or their domain — [.ai/memories/open-source-vocabulary.md](.ai/memories/open-source-vocabulary.md)
