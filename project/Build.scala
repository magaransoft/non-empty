import sbt.*

import Keys.*

object Build {

  val appName            = "non-empty"
  val globalScalaVersion = "3.9.0"

  def commonSettings: Seq[Def.Setting[?]] = Seq(
    organization      := "com.magaran",
    scalaVersion      := globalScalaVersion,
    usePipelining     := true,
    semanticdbEnabled := true,
    // Test settings
    Test / logBuffered       := false,
    Test / parallelExecution := false,
    Test / fork              := false,
  )
}
