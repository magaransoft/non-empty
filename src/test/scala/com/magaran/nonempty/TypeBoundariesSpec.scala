package com.magaran.nonempty

import scala.compiletime.testing.typeCheckErrors
import scala.compiletime.testing.Error

import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

/** What must not compile: the methods removed because their answer is fixed on a non-empty collection, `flatMap` to
  * something other than a collection or with the element type as its only type argument, and using a non-empty type
  * where its plain collection is expected, since there is no implicit conversion.
  *
  * Each check pins the message it expects, and a control beside it compiles, so a failure means the boundary moved, not
  * that the snippet broke.
  */
class TypeBoundariesSpec extends AnyFunSpec with Matchers {

  private def messages(errors: List[Error]): String = errors.map(_.message).mkString("\n")

  describe("NonEmptyVec") {
    it("offers none of the methods whose answer is fixed on a non-empty collection") {
      messages(typeCheckErrors("NonEmptyVec(1).isEmpty")) should include("isEmpty is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).nonEmpty")) should include("nonEmpty is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).headOption")) should include("headOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).lastOption")) should include("lastOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).maxOption")) should include("maxOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).minOption")) should include("minOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).maxByOption(identity)")) should include("maxByOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).minByOption(identity)")) should include("minByOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).reduceOption(_ + _)")) should include("reduceOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).reduceLeftOption(_ + _)")) should include(
        "reduceLeftOption is not a member of"
      )
      messages(typeCheckErrors("NonEmptyVec(1).reduceRightOption(_ + _)")) should include(
        "reduceRightOption is not a member of"
      )
    }

    it("offers their exact forms (control)") {
      typeCheckErrors("NonEmptyVec(1).head") shouldBe empty
      typeCheckErrors("NonEmptyVec(1).maxBy(identity)") shouldBe empty
      typeCheckErrors("NonEmptyVec(1).reduce(_ + _)") shouldBe empty
    }

    it("is not a Vector, nor an Iterable") {
      messages(typeCheckErrors("val vector: Vector[Int] = NonEmptyVec(1)")) should include("Required: Vector[Int]")
      messages(typeCheckErrors("val iterable: Iterable[Int] = NonEmptyVec(1)")) should include(
        "Required: Iterable[Int]"
      )
      messages(typeCheckErrors("List(1) ++ NonEmptyVec(2)")) should include("NonEmptyVec")
    }

    it("becomes a Vector through toVector (control)") {
      typeCheckErrors("val vector: Vector[Int] = NonEmptyVec(1).toVector") shouldBe empty
      typeCheckErrors("List(1) ++ NonEmptyVec(2).toVector") shouldBe empty
    }

    it("flat-maps only to collections, and says so") {
      messages(typeCheckErrors("NonEmptyVec(1).flatMap(number => number + 1)")) should include(
        "NonEmptyVec#flatMap needs a function returning a collection, but this one returns Int"
      )
    }

    it("flat-maps to any collection (control)") {
      typeCheckErrors("NonEmptyVec(1).flatMap(number => List(number))") shouldBe empty
      typeCheckErrors("NonEmptyVec(1).flatMap(number => NonEmptySet(number))") shouldBe empty
    }

    it("takes flatMap's two type arguments, not the element type alone") {
      messages(typeCheckErrors("NonEmptyVec(1).flatMap[AnyVal](number => List(number))")) should include(
        "Not enough type arguments"
      )
    }

    it("takes them both, or widens through the expected type (control)") {
      typeCheckErrors("NonEmptyVec(1).flatMap[List[Int], Vector[AnyVal]](number => List(number))") shouldBe empty
      typeCheckErrors("val all: Vector[AnyVal] = NonEmptyVec(1).flatMap(number => List(number))") shouldBe empty
    }
  }

  describe("NonEmptySet") {
    it("offers none of the methods whose answer is fixed on a non-empty collection") {
      messages(typeCheckErrors("NonEmptySet(1).isEmpty")) should include("isEmpty is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).nonEmpty")) should include("nonEmpty is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).headOption")) should include("headOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).lastOption")) should include("lastOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).maxOption")) should include("maxOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).minOption")) should include("minOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).maxByOption(identity)")) should include("maxByOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).minByOption(identity)")) should include("minByOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).reduceOption(_ + _)")) should include("reduceOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).reduceLeftOption(_ + _)")) should include(
        "reduceLeftOption is not a member of"
      )
      messages(typeCheckErrors("NonEmptySet(1).reduceRightOption(_ + _)")) should include(
        "reduceRightOption is not a member of"
      )
    }

    it("offers their exact forms (control)") {
      typeCheckErrors("NonEmptySet(1).head") shouldBe empty
      typeCheckErrors("NonEmptySet(1).maxBy(identity)") shouldBe empty
      typeCheckErrors("NonEmptySet(1).reduce(_ + _)") shouldBe empty
    }

    it("is not a Set, nor an Iterable") {
      messages(typeCheckErrors("val set: Set[Int] = NonEmptySet(1)")) should include("Required: Set[Int]")
      messages(typeCheckErrors("val iterable: Iterable[Int] = NonEmptySet(1)")) should include(
        "Required: Iterable[Int]"
      )
    }

    it("becomes a Set through toSet (control)") {
      typeCheckErrors("val set: Set[Int] = NonEmptySet(1).toSet") shouldBe empty
    }

    it("flat-maps only to collections, and says so") {
      messages(typeCheckErrors("NonEmptySet(1).flatMap(number => number + 1)")) should include(
        "NonEmptySet#flatMap needs a function returning a collection, but this one returns Int"
      )
    }

    it("flat-maps to any collection (control)") {
      typeCheckErrors("NonEmptySet(1).flatMap(number => List(number))") shouldBe empty
      typeCheckErrors("NonEmptySet(1).flatMap(number => NonEmptyVec(number))") shouldBe empty
    }

    it("takes flatMap's two type arguments, not the element type alone") {
      messages(typeCheckErrors("NonEmptySet(1).flatMap[AnyVal](number => List(number))")) should include(
        "Not enough type arguments"
      )
    }

    it("takes them both, or widens through the expected type (control)") {
      typeCheckErrors("NonEmptySet(1).flatMap[List[Int], Set[AnyVal]](number => List(number))") shouldBe empty
      typeCheckErrors("val all: Set[AnyVal] = NonEmptySet(1).flatMap(number => List(number))") shouldBe empty
    }
  }
}
