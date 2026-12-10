# Toolchain Traps

Found setting up build, 2026-12-10.

- `build.sbt` project cycle: root `.aggregate(consumerCheck)` + `consumerCheck.dependsOn(nonEmpty)` via `lazy val`
  refs → untyped = "Recursive lazy value needs type"; typed (`: Project`) = sbt 2 build eval HANGS after "loading
  project definition" (no err, no timeout). Fix: aggregate by name, `LocalProject("consumerCheck")`, no types.
- Cold load / build change → `sbt -batch "..."` w/ shell `timeout`, not `--client`: load err exits instead of waiting at
  interactive retry prompt. Hang w/ no output past "loading project definition" → suspect `build.sbt` eval, read
  `target/global-logging/*.log`.
- Nix flake sees git-tracked files only → new / copied `flake.nix` + `flake.lock` must be `git add`ed before
  `direnv exec`, else "Path 'flake.nix' ... is not tracked by Git".
- `scala-cli fmt` rejects `build.sbt` arg (treats as script, aborts whole run) → format `src project consumer-check`
  w/ scala-cli, `build.sbt` w/ `sbt --client scalafmtSbt`. scala-cli's native scalafmt download fails → falls back to
  JVM, fine.
- Scalatest `shouldBe` honors `strictEquality`: `Any` vs `String`, `SearchResult` (no `CanEqual`) don't compile →
  compare `toString` / fields.
- `println` in a spec doesn't reach `sbt --client` output → use scalatest `info(...)` for one-off dumps.
