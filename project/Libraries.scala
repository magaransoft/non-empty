import sbt.*

/** Dependency coordinates, one place, sky-core's shape. `Libraries.using(_.a, _.b)` keeps `build.sbt` readable. */
object Libraries {

  private val scalatestVersion = "3.2.19"

  def using(libs: Libraries.type => ModuleID*): Seq[ModuleID] = libs.map(x => x.apply(this))

  val scalatestFunspec        = "org.scalatest" %% "scalatest-funspec"        % scalatestVersion % Test
  val scalatestShouldMatchers = "org.scalatest" %% "scalatest-shouldmatchers" % scalatestVersion % Test

}
