package com.magaran.nonempty

import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

/** Every public, non-deprecated method of `Vector` / `Set` is offered as an extension method, or excluded here with
  * its reason. A method a new Scala version adds fails this spec until it is forwarded or excluded on purpose.
  *
  * Entries are `name/shape`, as [[ApiSurface]] reads them.
  */
class ApiCompletenessSpec extends AnyFunSpec with Matchers {

  /** Methods that only make sense on a collection that may be empty: their answer is fixed on a non-empty one. */
  private val meaningless: Map[String, String] = Map(
    "isEmpty/"            -> "always false",
    "nonEmpty/"           -> "always true",
    "headOption/"         -> "always Some: use head",
    "lastOption/"         -> "always Some: use last",
    "maxOption/"          -> "always Some: use max",
    "minOption/"          -> "always Some: use min",
    "maxByOption/1"       -> "always Some: use maxBy",
    "minByOption/1"       -> "always Some: use minBy",
    "reduceOption/1"      -> "always Some: use reduce",
    "reduceLeftOption/1"  -> "always Some: use reduceLeft",
    "reduceRightOption/1" -> "always Some: use reduceRight",
  )

  /** Members that are object or collection plumbing rather than operations on the elements. */
  private val plumbing: Map[String, String] = Map(
    "equals/1"            -> "a member of Any: available on every value already",
    "hashCode/0"          -> "a member of Any: available on every value already",
    "toString/0"          -> "a member of Any: available on every value already",
    "canEqual/1"          -> "the Equals protocol behind equals, not an operation",
    "iterableFactory/"    -> "the factory that rebuilds a Vector / Set, not an operation",
    "empty/"              -> "an empty collection of the same kind: the opposite of this type",
    "isTraversableAgain/" -> "always true for an immutable collection",
  )

  describe("NonEmptyVec") {
    val vectorApi = ApiSurface.publicMethods[Vector[Int]]
    val offered   = ApiSurface.extensionMethods[NonEmptyVec.Operations.type]
    val excluded  = meaningless ++ plumbing + ("className/" -> "the name toString prints, not an operation")

    it("declares no extension method in its companion, where one could overload the constructor apply") {
      ApiSurface.extensionMethods[NonEmptyVec.type] shouldBe empty
    }

    it("reads both surfaces, overloads by shape") {
      vectorApi should contain allOf ("map/1", "scan/1,1", "head/", "indexOf/1", "indexOf/2")
      offered should contain allOf ("map/1", "scan/1,1", "head/", "indexOf/1", "indexOf/2")
    }

    it("offers every public Vector method it does not exclude") {
      vectorApi.diff(offered).diff(excluded.keySet) shouldBe empty
    }

    it("offers nothing Vector does not have") {
      offered.diff(vectorApi) shouldBe empty
    }

    it("excludes only methods Vector has and that it does not offer") {
      excluded.keySet.diff(vectorApi) shouldBe empty
      excluded.keySet.intersect(offered) shouldBe empty
    }
  }

  describe("NonEmptySet") {
    val setApi   = ApiSurface.publicMethods[Set[Int]]
    val offered  = ApiSurface.extensionMethods[NonEmptySet.Operations.type]
    val excluded = meaningless ++ plumbing

    it("declares no extension method in its companion, where one could overload the constructor apply") {
      ApiSurface.extensionMethods[NonEmptySet.type] shouldBe empty
    }

    it("reads both surfaces, overloads by shape") {
      setApi should contain allOf ("map/1", "subsets/0", "subsets/1", "head/")
      offered should contain allOf ("map/1", "subsets/0", "subsets/1", "head/")
    }

    it("offers every public Set method it does not exclude") {
      setApi.diff(offered).diff(excluded.keySet) shouldBe empty
    }

    it("offers nothing Set does not have") {
      offered.diff(setApi) shouldBe empty
    }

    it("excludes only methods Set has and that it does not offer") {
      excluded.keySet.diff(setApi) shouldBe empty
      excluded.keySet.intersect(offered) shouldBe empty
    }
  }
}
