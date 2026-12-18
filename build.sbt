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
    scmInfo := Some(
      ScmInfo(
        browseUrl = uri("https://github.com/magaransoft/non-empty"),
        connection = "scm:git:https://github.com/magaransoft/non-empty.git",
      )
    ),
    developers := List(
      Developer(
        id = "NovaMage",
        name = "Ángel Felipe Blanco Guzmán",
        email = "novamage@magaran.com",
        url = uri("https://github.com/NovaMage"),
      )
    ),
    pgpSigningKey        := Some("E20C31E38E557DEEC82006986DC61FDE08C36DE2"),
    pomIncludeRepository := { _ => false },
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

// Publishing: Maven Central, sbt-release driven, as svalidator does. A release signs into the local staging directory
// and `sonaUpload` uploads it to the Central Portal, where the deployment waits for the owner to publish it by hand.
import sbtrelease.ReleaseStateTransformations.*

releaseUseGlobalVersion   := false
ThisBuild / versionScheme := Some("semver-spec")
ThisBuild / publishTo := {
  val centralSnapshots = "https://central.sonatype.com/repository/maven-snapshots/"
  if (isSnapshot.value) Some("central-snapshots" at centralSnapshots)
  else localStaging.value
}
releaseProcess := Seq[ReleaseStep](
  checkSnapshotDependencies,
  inquireVersions,
  runClean,
  releaseStepCommand("testFull"), // not runTest: sbt 2's `test` is incremental and can skip the whole suite
  setReleaseVersion,
  commitReleaseVersion,
  tagRelease,
  releaseStepCommand("publishSigned"),
  releaseStepCommand("sonaUpload"),
  setNextVersion,
  commitNextVersion,
  pushChanges,
)
