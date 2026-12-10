/*
 * non-empty — non-empty collection types for Scala 3.
 *
 * Targets JDK 21 LTS bytecode via `-release 21` regardless of the (possibly
 * newer) build JDK; the flake pins the local toolchain. Build, compiler options
 * and publishing mirror SEA's.
 */

val globalCrossModuleOptions = Vector(
  "-deprecation",
  "-feature",
  "-preview",
  "-Xmax-inlines",
  "64",
  "-Yexplicit-nulls",
  "-language:strictEquality",
  "-Wunused:all",
  "-Wnonunit-statement",
  "-Wvalue-discard",
  "-Wconf:src=target/.*:s",
  "-Werror",
  "-release",
  "21",
)

// `-Wnonunit-statement` flags test-body discards from scalatest matchers, and
// `-Wvalue-discard` would be similarly noisy. Tests strip both for that reason.
val excludedOptionsFromTesting = Set("-Wnonunit-statement", "-Wvalue-discard")

// scalatest's `shouldBe` and friends predate Scala 3's `infix` annotation; without this the
// test sources drown in "Alphanumeric method ... not declared infix" warnings under -Werror.
val additionalTestScalacOptions = Vector("-Wconf:msg=is not declared infix:s")

ThisBuild / scalacOptions := globalCrossModuleOptions
Test / scalacOptions := globalCrossModuleOptions.filterNot(
  excludedOptionsFromTesting.contains
) ++ additionalTestScalacOptions

lazy val nonEmpty = (project in file("."))
  .settings(Build.commonSettings *)
  .settings(
    name        := "non-empty",
    description := "Non-empty collection types for Scala 3: NonEmptyVec and NonEmptySet.",
    licenses    := Seq("MIT" -> uri("https://github.com/magaransoft/non-empty/blob/main/LICENSE")),
    homepage    := Some(uri("https://github.com/magaransoft/non-empty")),
    libraryDependencies ++= Libraries.using(_.scalatestFunspec, _.scalatestShouldMatchers),
  )
  .aggregate(LocalProject("consumerCheck")) // by name: a direct reference would make the two lazy vals recursive

// Code written the way an application uses the library, compiled as main code under the full option set the
// applications compile with (`.ai/memories/app-compiler-options.md`), so no test-only relaxation hides a warning.
// Never published.
lazy val consumerCheck = (project in file("consumer-check"))
  .settings(Build.commonSettings *)
  .settings(name := "non-empty-consumer-check", publish / skip := true)
  .dependsOn(nonEmpty)

// Publishing: GitHub Packages, sbt-release driven, mirroring SEA.
import sbtrelease.ReleaseStateTransformations.*

releaseUseGlobalVersion   := false
ThisBuild / versionScheme := Some("semver-spec")
ThisBuild / publishTo     := Some("GitHub Packages" at "https://maven.pkg.github.com/magaransoft/non-empty")
ThisBuild / resolvers += "GitHub Packages" at "https://maven.pkg.github.com/magaransoft/non-empty"
ThisBuild / credentials ++= sys.env
  .get("GH_ACTIONS_READ_PACKAGES_TOKEN")
  .map(token => Credentials("GitHub Package Registry", "maven.pkg.github.com", "_", token))
  .toSeq
ThisBuild / credentials ++= sys.env
  .get("GITHUB_TOKEN")
  .map(token => Credentials("GitHub Package Registry", "maven.pkg.github.com", "_", token))
  .toSeq
releaseProcess := Seq[ReleaseStep](
  checkSnapshotDependencies,
  inquireVersions,
  runClean,
  releaseStepCommand("testFull"), // not runTest: sbt 2's `test` is incremental and can skip the whole suite
  setReleaseVersion,
  commitReleaseVersion,
  tagRelease,
  setNextVersion,
  commitNextVersion,
  pushChanges,
)
