package com.magaran.nonempty

import scala.compiletime.testing.typeCheckErrors
import scala.compiletime.testing.Error

import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

/** What must not compile: the methods removed because their answer is fixed on a non-empty collection, and the
  * deprecated ones every `IterableOnce` gets, refused with what to use instead; `flatMap` to something other than a
  * collection; using a non-empty type where its plain collection is expected, since there is no implicit conversion;
  * and comparing two values under strict equality when their element type has no `CanEqual`. Where the standard
  * library takes an `IterableOnce`, both types go.
  *
  * Each check pins the message it expects, and a control beside it compiles, so a failure means the boundary moved, not
  * that the snippet broke.
  */
class TypeBoundariesSpec extends AnyFunSpec with Matchers {

  private def messages(errors: List[Error]): String = errors.map(_.message).mkString("\n")

  describe("NonEmptyVec") {
    it("offers none of the methods whose answer is fixed on a non-empty collection") {
      messages(typeCheckErrors("NonEmptyVec(1).isEmpty")) should include("isEmpty is always false")
      messages(typeCheckErrors("NonEmptyVec(1).nonEmpty")) should include("nonEmpty is always true")
      messages(typeCheckErrors("NonEmptyVec(1).headOption")) should include("headOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).lastOption")) should include("lastOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).maxOption")) should include("maxOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).minOption")) should include("minOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).maxByOption(identity)")) should include("maxByOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).minByOption(identity)")) should include("minByOption is not a member of")
      messages(typeCheckErrors("NonEmptyVec(1).reduceOption(_ + _)")) should include("use reduce")
      messages(typeCheckErrors("NonEmptyVec(1).reduceLeftOption(_ + _)")) should include("use reduceLeft")
      messages(typeCheckErrors("NonEmptyVec(1).reduceRightOption(_ + _)")) should include("use reduceRight")
      messages(typeCheckErrors("(NonEmptyVec(1): NonEmptyIterableOnce[Int]).isEmpty")) should include(
        "isEmpty is always false"
      )
    }

    it("refuses the deprecated methods every IterableOnce gets, with what to use instead") {
      messages(typeCheckErrors("NonEmptyVec(1).toIterator")) should include("use iterator")
      messages(typeCheckErrors("NonEmptyVec(1).toStream")) should include("use to(LazyList)")
      messages(typeCheckErrors("NonEmptyVec(1).toIterable")) should include("use to(Iterable)")
      messages(typeCheckErrors("NonEmptyVec(1).toTraversable")) should include("use to(Iterable)")
      messages(
        typeCheckErrors("NonEmptyVec(1).copyToBuffer(scala.collection.mutable.Buffer.empty[Int])")
      ) should include("use destination ++= elements")
      messages(typeCheckErrors("(0 /: NonEmptyVec(1))(_ + _)")) should include("use foldLeft")
      messages(typeCheckErrors("(NonEmptyVec(1) :\\ 0)(_ + _)")) should include("use foldRight")
    }

    it("refuses a named call in the deprecated extension's spelling too, rather than reaching the extension") {
      messages(typeCheckErrors("NonEmptyVec(1, 2).reduceOption(f = (left: Int, right: Int) => left + right)")) should
        include("use reduce")
      messages(
        typeCheckErrors(
          "(NonEmptyVec(1, 2): NonEmptyIterableOnce[Int]).reduceLeftOption(f = (left: Int, right: Int) => left + right)"
        )
      ) should include("use reduceLeft")
      messages(
        typeCheckErrors("NonEmptyVec(1).copyToBuffer(dest = scala.collection.mutable.Buffer.empty[Int])")
      ) should include("use destination ++= elements")
    }

    it("names a replacement that compiles on a value typed as the parent too") {
      messages(typeCheckErrors("(NonEmptyVec(1, 2): NonEmptyIterableOnce[Int]).reduceOption(_ + _)")) should include(
        "iterator.reduce on a NonEmptyIterableOnce"
      )
      messages(typeCheckErrors("(NonEmptyVec(1, 2): NonEmptyIterableOnce[Int]).toIterable")) should include(
        "iterator.to(Iterable) on a NonEmptyIterableOnce"
      )
      messages(typeCheckErrors("(0 /: (NonEmptyVec(1, 2): NonEmptyIterableOnce[Int]))(_ + _)")) should include(
        "iterator.foldLeft on a NonEmptyIterableOnce"
      )
    }

    it("compiles those replacements on a value typed as the parent, with no deprecated call (control)") {
      // This file compiles with -deprecation and -Werror: a replacement that reached a deprecated extension would fail.
      val parent: NonEmptyIterableOnce[Int] = NonEmptyVec(1, 2)
      parent.iterator.reduce(_ + _) shouldBe 3
      parent.iterator.reduceLeft(_ + _) shouldBe 3
      parent.iterator.reduceRight(_ + _) shouldBe 3
      parent.iterator.to(Iterable).toList shouldBe List(1, 2)
      parent.iterator.to(LazyList).toList shouldBe List(1, 2)
      parent.iterator.foldLeft(0)(_ + _) shouldBe 3
      parent.iterator.foldRight(0)(_ + _) shouldBe 3
      (scala.collection.mutable.Buffer.empty[Int] ++= parent).toList shouldBe List(1, 2)
    }

    it("answers them as any IterableOnce does where it is taken as one: the refusal binds only to its own type") {
      // Code that takes a plain IterableOnce calls the standard deprecated extensions, which read the elements.
      @annotation.nowarn("cat=deprecation")
      def answers(elements: IterableOnce[Int]): (Boolean, Option[Int]) =
        (elements.isEmpty, elements.reduceOption(_ + _))
      val (vectorEmpty, vectorSum) = answers(NonEmptyVec(1, 2))
      val (setEmpty, setSum)       = answers(NonEmptySet(1, 2))
      vectorEmpty shouldBe false
      vectorSum shouldBe Some(3)
      setEmpty shouldBe false
      setSum shouldBe Some(3)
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
      messages(typeCheckErrors("Vector(1).endsWith(NonEmptyVec(1))")) should include("Required: Iterable[Int]")
    }

    it("becomes a Vector through toVector, and goes where an IterableOnce goes (control)") {
      typeCheckErrors("val vector: Vector[Int] = NonEmptyVec(1).toVector") shouldBe empty
      typeCheckErrors("Vector(1).endsWith(NonEmptyVec(1).toVector)") shouldBe empty
      typeCheckErrors("val once: IterableOnce[Int] = NonEmptyVec(1)") shouldBe empty
      typeCheckErrors("List(1) ++ NonEmptyVec(2)") shouldBe empty
    }

    it("flat-maps only to collections, and says so") {
      messages(typeCheckErrors("NonEmptyVec(1).flatMap(number => number + 1)")) should include(
        "None of the overloaded alternatives of method flatMap in class NonEmptyVec"
      )
    }

    it("takes no row conversion on nested non-empty rows: the non-empty flatten and transpose are chosen first") {
      messages(
        typeCheckErrors("NonEmptyVec(NonEmptyVec(1, 2)).flatten[Int](using (row: NonEmptyVec[Int]) => row.toVector)")
      ) should include("Missing arguments for method apply in class NonEmptyVec")
      messages(
        typeCheckErrors("NonEmptyVec(NonEmptyVec(1, 2)).transpose[Int](using (row: NonEmptyVec[Int]) => row.toVector)")
      ) should include("Missing arguments for method apply in class NonEmptyVec")
    }

    it("takes a row conversion through flatMap, which the standard flatten(using f) is, and toVector (control)") {
      val rows: NonEmptyVec[NonEmptyVec[Int]]           = NonEmptyVec(NonEmptyVec(1, 2))
      val select: NonEmptyVec[Int] => IterableOnce[Int] = _.iterator.filter(_ > 1)
      val selected: Vector[Int]                         = rows.flatMap(select)
      selected shouldBe Vector(rows.head).flatten(using select)
      val reversed: NonEmptyVec[Int] => Iterable[Int] = _.toVector.reverse
      rows.toVector.transpose(using reversed) shouldBe Vector(Vector(2), Vector(1))
    }

    it("flat-maps to any collection, with the element type alone or the expected type, as Vector does (control)") {
      typeCheckErrors("NonEmptyVec(1).flatMap(number => List(number))") shouldBe empty
      typeCheckErrors("NonEmptyVec(1).flatMap(number => NonEmptySet(number))") shouldBe empty
      typeCheckErrors("NonEmptyVec(1).flatMap[AnyVal](number => List(number))") shouldBe empty
      typeCheckErrors("val all: Vector[AnyVal] = NonEmptyVec(1).flatMap(number => List(number))") shouldBe empty
    }

    it("compares under strict equality only when its element types do, as Vector does") {
      messages(typeCheckErrors("NonEmptyVec(Item(1)) == NonEmptyVec(Item(1))")) should include(
        "cannot be compared with == or !="
      )
      messages(typeCheckErrors("Vector(Item(1)) == Vector(Item(1))")) should include("cannot be compared with == or !=")
    }

    it("compares two values whose element type derives CanEqual (control)") {
      typeCheckErrors("NonEmptyVec(EquatableItem(1)) == NonEmptyVec(EquatableItem(1))") shouldBe empty
      (NonEmptyVec(EquatableItem(1)) == NonEmptyVec(EquatableItem(1))) shouldBe true
      (NonEmptyVec(EquatableItem(1)) == NonEmptyVec(EquatableItem(2))) shouldBe false
    }

    it("compares two values when a CanEqual for the element type is given rather than derived (control)") {
      given CanEqual[Item, Item] = CanEqual.derived
      typeCheckErrors("NonEmptyVec(Item(1)) == NonEmptyVec(Item(1))") shouldBe empty
      (NonEmptyVec(Item(1)) == NonEmptyVec(Item(1))) shouldBe true
      (NonEmptyVec(Item(1)) == NonEmptyVec(Item(2))) shouldBe false
    }
  }

  describe("NonEmptySet") {
    it("offers none of the methods whose answer is fixed on a non-empty collection") {
      messages(typeCheckErrors("NonEmptySet(1).isEmpty")) should include("isEmpty is always false")
      messages(typeCheckErrors("NonEmptySet(1).nonEmpty")) should include("nonEmpty is always true")
      messages(typeCheckErrors("NonEmptySet(1).headOption")) should include("headOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).lastOption")) should include("lastOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).maxOption")) should include("maxOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).minOption")) should include("minOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).maxByOption(identity)")) should include("maxByOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).minByOption(identity)")) should include("minByOption is not a member of")
      messages(typeCheckErrors("NonEmptySet(1).reduceOption(_ + _)")) should include("use reduce")
      messages(typeCheckErrors("NonEmptySet(1).reduceLeftOption(_ + _)")) should include("use reduceLeft")
      messages(typeCheckErrors("NonEmptySet(1).reduceRightOption(_ + _)")) should include("use reduceRight")
    }

    it("refuses the deprecated methods every IterableOnce gets, with what to use instead") {
      messages(typeCheckErrors("NonEmptySet(1).toIterator")) should include("use iterator")
      messages(typeCheckErrors("NonEmptySet(1).toStream")) should include("use to(LazyList)")
      messages(typeCheckErrors("NonEmptySet(1).toIterable")) should include("use to(Iterable)")
      messages(typeCheckErrors("NonEmptySet(1).toTraversable")) should include("use to(Iterable)")
      messages(
        typeCheckErrors("NonEmptySet(1).copyToBuffer(scala.collection.mutable.Buffer.empty[Int])")
      ) should include("use destination ++= elements")
      messages(typeCheckErrors("(0 /: NonEmptySet(1))(_ + _)")) should include("use foldLeft")
      messages(typeCheckErrors("(NonEmptySet(1) :\\ 0)(_ + _)")) should include("use foldRight")
      messages(typeCheckErrors("NonEmptySet(1).sameElements(List(1))")) should include(
        "sameElements is deprecated on a Set"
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
      messages(typeCheckErrors("Set(1).union(NonEmptySet(1))")) should include("Required: scala.collection.Set[Int]")
    }

    it("becomes a Set through toSet, and goes where an IterableOnce goes (control)") {
      typeCheckErrors("val set: Set[Int] = NonEmptySet(1).toSet") shouldBe empty
      typeCheckErrors("Set(1).union(NonEmptySet(1).toSet)") shouldBe empty
      typeCheckErrors("val once: IterableOnce[Int] = NonEmptySet(1)") shouldBe empty
      typeCheckErrors("Set(1) ++ NonEmptySet(2)") shouldBe empty
    }

    it("flat-maps only to collections, and says so") {
      messages(typeCheckErrors("NonEmptySet(1).flatMap(number => number + 1)")) should include(
        "None of the overloaded alternatives of method flatMap in class NonEmptySet"
      )
    }

    it("takes no row conversion on nested non-empty rows: the non-empty flatten and transpose are chosen first") {
      messages(
        typeCheckErrors("NonEmptySet(NonEmptySet(1, 2)).flatten[Int](using (row: NonEmptySet[Int]) => row.toSet)")
      ) should include("Missing arguments for method apply in class NonEmptySet")
      messages(
        typeCheckErrors("NonEmptySet(NonEmptySet(1, 2)).transpose[Int](using (row: NonEmptySet[Int]) => row.toSet)")
      ) should include("Missing arguments for method apply in class NonEmptySet")
    }

    it("takes a row conversion through flatMap, which the standard flatten(using f) is, and toSet (control)") {
      val rows: NonEmptySet[NonEmptySet[Int]]           = NonEmptySet(NonEmptySet(1, 2))
      val select: NonEmptySet[Int] => IterableOnce[Int] = _.iterator.filter(_ > 1)
      val selected: Set[Int]                            = rows.flatMap(select)
      selected shouldBe Set(rows.head).flatten(using select)
      val asSet: NonEmptySet[Int] => Iterable[Int] = _.toSet
      rows.toSet.transpose(using asSet) shouldBe Set(Set(1), Set(2))
      // Rows of vectors in a set: toVector would give a NonEmptyVec of rows, which the nested extension takes again.
      val vectorRows: NonEmptySet[NonEmptyVec[Int]]   = NonEmptySet(NonEmptyVec(1, 2))
      val reversed: NonEmptyVec[Int] => Iterable[Int] = _.toVector.reverse
      vectorRows.toSet.transpose(using reversed) shouldBe Set(Set(2), Set(1))
      messages(
        typeCheckErrors(
          "NonEmptySet(NonEmptyVec(1, 2)).toVector.transpose(using (row: NonEmptyVec[Int]) => row.toVector.reverse)"
        )
      ) should include("Missing arguments for method apply in class NonEmptyVec")
    }

    it("flat-maps to any collection, with the element type alone or the expected type, as Set does (control)") {
      typeCheckErrors("NonEmptySet(1).flatMap(number => List(number))") shouldBe empty
      typeCheckErrors("NonEmptySet(1).flatMap(number => NonEmptyVec(number))") shouldBe empty
      typeCheckErrors("NonEmptySet(1).flatMap[AnyVal](number => List(number))") shouldBe empty
      typeCheckErrors("val all: Set[AnyVal] = NonEmptySet(1).flatMap(number => List(number))") shouldBe empty
    }

    it("compares under strict equality only when its element types do, as Set does") {
      messages(typeCheckErrors("NonEmptySet(Item(1)) == NonEmptySet(Item(1))")) should include(
        "cannot be compared with == or !="
      )
      messages(typeCheckErrors("Set(Item(1)) == Set(Item(1))")) should include("cannot be compared with == or !=")
    }

    it("compares two values whose element type derives CanEqual (control)") {
      typeCheckErrors("NonEmptySet(EquatableItem(1)) == NonEmptySet(EquatableItem(1))") shouldBe empty
      (NonEmptySet(EquatableItem(1)) == NonEmptySet(EquatableItem(1))) shouldBe true
      (NonEmptySet(EquatableItem(1)) == NonEmptySet(EquatableItem(2))) shouldBe false
    }

    it("compares two values when a CanEqual for the element type is given rather than derived (control)") {
      given CanEqual[Item, Item] = CanEqual.derived
      typeCheckErrors("NonEmptySet(Item(1)) == NonEmptySet(Item(1))") shouldBe empty
      (NonEmptySet(Item(1)) == NonEmptySet(Item(1))) shouldBe true
      (NonEmptySet(Item(1)) == NonEmptySet(Item(2))) shouldBe false
    }
  }
}

/** An element type with no `CanEqual` of its own: under strict equality, a collection of it compares only where one is
  * given.
  */
final case class Item(value: Int)

/** The same element type deriving `CanEqual`, which makes collections of it comparable. */
final case class EquatableItem(value: Int) derives CanEqual
