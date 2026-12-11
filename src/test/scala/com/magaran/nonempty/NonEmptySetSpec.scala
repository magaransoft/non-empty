package com.magaran.nonempty

import java.util.concurrent.atomic.AtomicInteger

import scala.collection.immutable.HashMap
import scala.collection.immutable.HashSet
import scala.collection.immutable.IntMap
import scala.collection.immutable.ListSet
import scala.collection.immutable.LongMap
import scala.collection.immutable.TreeSet
import scala.collection.mutable

import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

/** Every extension method answers what the same `Set` method answers. Each result is ascribed its type, so the spec
  * pins the result types too: `NonEmptySet` where an element is guaranteed, a plain `Set` where none is.
  */
class NonEmptySetSpec extends AnyFunSpec with Matchers {

  private val set: Set[Int]             = Set(1, 2, 3)
  private val numbers: NonEmptySet[Int] = NonEmptySet(1, 2, 3)

  describe("construction") {
    it("builds from an element and more, dropping duplicates") {
      NonEmptySet(1, 2, 3, 3).toSet shouldBe set
      NonEmptySet(7).toSet shouldBe Set(7)
    }

    it("parses a non-empty collection, reusing an immutable Set") {
      NonEmptySet.parse(List(1, 1, 2)).map(_.toSet) shouldBe Some(Set(1, 2))
      NonEmptySet.parse(set).exists(_.toSet eq set) shouldBe true
    }

    it("parses an empty collection to None") {
      NonEmptySet.parse(Set.empty[Int]) shouldBe None
      NonEmptySet.parse(Iterator.empty[Int]) shouldBe None
    }

    it("builds unchecked from a non-empty collection, reusing an immutable Set") {
      NonEmptySet.unsafeFrom(List(2, 1)).toSet shouldBe Set(1, 2)
      (NonEmptySet.unsafeFrom(set).toSet eq set) shouldBe true
    }

    it("refuses an empty collection when built unchecked") {
      val thrown = the[IllegalArgumentException] thrownBy NonEmptySet.unsafeFrom(Nil)
      thrown.getMessage should include("at least one required")
    }

    it(
      "rebuilds a sorted set, or one with its own equality, into the set Set(...) builds, at its own element type too"
    ) {
      val lower = TreeSet("a")(using Ordering.by[String, String](_.toLowerCase))
      lower.contains("A") shouldBe true
      val parsed = NonEmptySet.parse(lower)
      parsed.exists(_.contains("A")) shouldBe false
      parsed.exists(_.contains("a")) shouldBe true
      val unchecked = NonEmptySet.unsafeFrom(lower)
      unchecked.contains("A") shouldBe false
      unchecked.toSet shouldBe Set("a")
      (unchecked.toSet eq lower) shouldBe false
    }

    it("rebuilds a set whose element type widens, with ordinary equality") {
      val caseInsensitive                   = TreeSet("A")(using Ordering.by[String, String](_.toLowerCase))
      val widened: Option[NonEmptySet[Any]] = NonEmptySet.parse[Any](caseInsensitive)
      widened.exists(_.contains(42)) shouldBe false
      widened.exists(_.contains("A")) shouldBe true
      NonEmptySet.unsafeFrom[Any](caseInsensitive).contains(42) shouldBe false
    }

    it("rebuilds a map's key set whose element type widens, so membership answers rather than throws") {
      val intKeys: Set[Int]                        = IntMap(1 -> "one").keySet
      val longKeys: Set[Long]                      = LongMap(1L -> "one").keySet
      val widened: Option[NonEmptySet[Any]]        = NonEmptySet.parse[Any](intKeys)
      val byExpectedType: Option[NonEmptySet[Any]] = NonEmptySet.parse(intKeys)
      byExpectedType.exists(_.contains("other")) shouldBe false
      widened.exists(_.contains("other")) shouldBe false
      widened.exists(_.contains(1)) shouldBe true
      widened.exists(_.incl("other").contains("other")) shouldBe true
      NonEmptySet.unsafeFrom[Any](intKeys).contains("other") shouldBe false
      NonEmptySet.parse[Any](longKeys).exists(_.contains("other")) shouldBe false
      NonEmptySet.unsafeFrom[Any](longKeys).contains("other") shouldBe false
    }

    it("rebuilds a map's key set at its own element type too, into the set Set(...) builds") {
      val keys: Set[Int] = IntMap(1 -> "one").keySet
      NonEmptySet.parse(keys).exists(_.toSet eq keys) shouldBe false
      NonEmptySet.parse(keys).map(_.toSet) shouldBe Some(Set(1))
      (NonEmptySet.unsafeFrom(keys).toSet eq keys) shouldBe false
    }

    it("keeps a set Set(...) builds, at a wider element type too, since it tests membership with plain equality") {
      val hashSet: Set[Int] = HashSet(1, 2, 3, 4, 5)
      val small: Set[Int]   = Set(1, 2, 3)
      NonEmptySet.parse[Any](hashSet).exists(_.toSet eq hashSet) shouldBe true
      (NonEmptySet.unsafeFrom[Any](hashSet).toSet eq hashSet) shouldBe true
      (NonEmptySet.unsafeFrom[Any](small).toSet eq small) shouldBe true
      NonEmptySet.unsafeFrom[Any](hashSet).contains("other") shouldBe false
    }

    it("rebuilds a list set, which Set(...) never builds") {
      val listSet: Set[Int] = ListSet(1, 2)
      val rebuilt           = NonEmptySet.unsafeFrom(listSet).toSet
      (rebuilt eq listSet) shouldBe false
      rebuilt.isInstanceOf[ListSet[?]] shouldBe false
      rebuilt shouldBe Set(1, 2)
    }

    it("checks membership in the set it builds when applied right away, not in the element it was built from") {
      val inner = NonEmptySet(7)
      NonEmptySet(inner)(inner) shouldBe true
    }
  }

  describe("equality") {
    it("compares two non-empty sets by their elements") {
      (NonEmptySet(1, 2) == NonEmptySet(2, 1)) shouldBe true
      (NonEmptySet("a") != NonEmptySet("b")) shouldBe true
    }

    it("agrees with its hash code, and compares the same both ways, whatever set it was built from") {
      val caseInsensitive = Ordering.by[String, String](_.toLowerCase)
      val lower           = NonEmptySet.unsafeFrom(TreeSet("a")(using caseInsensitive))
      val upper           = NonEmptySet.unsafeFrom(TreeSet("A")(using caseInsensitive))
      (lower == upper) shouldBe false
      (lower == NonEmptySet("a")) shouldBe true
      (NonEmptySet("a") == lower) shouldBe true
      (upper == NonEmptySet("a")) shouldBe false
      (NonEmptySet("a") == upper) shouldBe false
      lower.hashCode() shouldBe NonEmptySet("a").hashCode()
      HashMap(lower -> 1).get(NonEmptySet("a")) shouldBe Some(1)
      HashMap(lower -> 1).get(upper) shouldBe None
    }
  }

  describe("leaving the type") {
    it("gives back the very Set it wraps") {
      val plain: Set[Int] = numbers.toSet
      plain shouldBe set
      (NonEmptySet.unsafeFrom(set).toSet eq set) shouldBe true
      val inferred          = numbers.toSet
      val ownType: Set[Int] = inferred
      (ownType eq numbers.toSet) shouldBe true
    }

    it("keeps the instance at the set's own element type, in generic code too") {
      def atOwnType[T](values: NonEmptySet[T]): Set[T] = values.toSet
      val plain: Set[Int]                              = HashSet(1, 2, 3, 4, 5)
      val elements                                     = NonEmptySet.unsafeFrom(plain)
      (elements.toSet eq plain) shouldBe true
      elements.toSet.contains(5) shouldBe true
      (atOwnType(elements) eq plain) shouldBe true
    }

    it("widens to a plain Set of a wider element type, as Set#toSet does") {
      val explicit: Set[Any] = numbers.toSet[Any]
      val expected: Set[Any] = numbers.toSet
      // Strict equality has no CanEqual for Any, so compare membership.
      explicit.size shouldBe 3
      explicit.contains(2) shouldBe true
      expected.size shouldBe 3
      expected.contains(2) shouldBe true
      expected.contains("other") shouldBe false
    }

    it("widens to the very set it wraps, which answers membership at the wider type, as Set#toSet does") {
      def widened[T, U >: T](values: NonEmptySet[T]): Set[U] = values.toSet
      val caseInsensitive                                    = TreeSet("A")(using Ordering.by[String, String](_.toLowerCase))
      val sortedAsAny: Set[Any]                              = NonEmptySet.unsafeFrom(caseInsensitive).toSet
      sortedAsAny.contains(42) shouldBe false
      sortedAsAny.contains("A") shouldBe true
      val keys: Set[Int] = IntMap(1 -> "one").keySet
      NonEmptySet.unsafeFrom(keys).toSet[Any].contains("other") shouldBe false
      widened[Int, Any](NonEmptySet.unsafeFrom(keys)).contains("other") shouldBe false
      val hashSet: Set[Int] = HashSet(1, 2, 3, 4, 5)
      (NonEmptySet.unsafeFrom(hashSet).toSet[Any] eq hashSet) shouldBe true
      (widened[Int, Any](NonEmptySet.unsafeFrom(hashSet)) eq hashSet) shouldBe true
    }

    it("lists the elements in the set's own iteration order") {
      val plain = Set.from(1 to 10)
      NonEmptySet.unsafeFrom(plain).toList shouldBe plain.iterator.toList
      NonEmptySet.unsafeFrom(plain).toVector.toVector shouldBe plain.iterator.toVector
    }

    it("converts to the non-empty Vector and List") {
      val vector: NonEmptyVec[Int] = numbers.toVector
      vector.toVector.sorted shouldBe Vector(1, 2, 3)
      val list: ::[Int] = numbers.toList
      list.sorted shouldBe List(1, 2, 3)
    }

    it("converts to the other collections as Set does") {
      numbers.toSeq.sorted shouldBe Seq(1, 2, 3)
      numbers.toIndexedSeq.sorted shouldBe IndexedSeq(1, 2, 3)
      numbers.toArray.toSet shouldBe set
      numbers.toBuffer.toSet shouldBe set
      NonEmptySet((1, "a")).toMap shouldBe Map(1 -> "a")
      numbers.to(List).sorted shouldBe List(1, 2, 3)
      numbers.iterator.toSet shouldBe set
      numbers.view.map(_ * 2).toSet shouldBe Set(2, 4, 6)
      numbers.stepper.estimateSize shouldBe set.stepper.estimateSize
    }

    it("zips lazily, building a Set") {
      val sums: Set[Int] = NonEmptySet(1).lazyZip(List(10)).map(_ + _)
      sums shouldBe Set(11)
    }
  }

  describe("membership and size") {
    it("answers as Set does") {
      numbers(2) shouldBe true
      numbers(9) shouldBe false
      numbers.contains(3) shouldBe true
      numbers.subsetOf(Set(1, 2, 3, 4)) shouldBe true
      set.contains(numbers.head) shouldBe true
      set.contains(numbers.last) shouldBe true
      numbers.size shouldBe 3
      numbers.knownSize shouldBe set.knownSize
      numbers.sizeCompare(2) shouldBe set.sizeCompare(2)
      numbers.sizeCompare(List(1, 2, 3)) shouldBe 0
      (numbers.sizeIs == 3) shouldBe true
    }
  }

  describe("adding") {
    it("keeps the set non-empty") {
      val plus: NonEmptySet[Int] = numbers + 4
      plus.toSet shouldBe set + 4
      val included: NonEmptySet[Int] = numbers.incl(4)
      included.toSet shouldBe set.incl(4)
      val concatenated: NonEmptySet[Int] = numbers ++ List(4, 5)
      concatenated.toSet shouldBe set ++ List(4, 5)
      val concat: NonEmptySet[Int] = numbers.concat(Nil)
      concat.toSet shouldBe set
      val united: NonEmptySet[Int] = numbers.union(Set(9))
      united.toSet shouldBe set.union(Set(9))
      val unitedOperator: NonEmptySet[Int] = numbers | Set(9)
      unitedOperator.toSet shouldBe (set | Set(9))
    }

    it("parses a non-empty set, checked or not, by reusing the set it wraps, without rehashing it") {
      val plain   = HashSet.from((1 to 4096).map(NonEmptySetSpec.CountedElement(_)))
      val wrapped = NonEmptySet.unsafeFrom(plain)
      NonEmptySetSpec.hashCodeCalls.set(0)
      val parsed    = NonEmptySet.parse(wrapped)
      val unchecked = NonEmptySet.unsafeFrom(wrapped)
      NonEmptySetSpec.hashCodeCalls.get shouldBe 0
      parsed.exists(_.toSet eq plain) shouldBe true
      (unchecked.toSet eq plain) shouldBe true
    }

    it("adds a non-empty set's elements without rehashing them, as Set does with a HashSet's") {
      val plain   = HashSet.from((1 to 4096).map(NonEmptySetSpec.CountedElement(_)))
      val left    = NonEmptySet.unsafeFrom(plain)
      val right   = NonEmptySet.unsafeFrom(plain.excl(NonEmptySetSpec.CountedElement(1)))
      val removed = NonEmptySetSpec.CountedElement(4096)
      NonEmptySetSpec.hashCodeCalls.set(0)
      val joined: NonEmptySet[NonEmptySetSpec.CountedElement]       = left ++ right
      val concatenated: NonEmptySet[NonEmptySetSpec.CountedElement] = left.concat(right)
      NonEmptySetSpec.hashCodeCalls.get shouldBe 0
      joined.size shouldBe 4096
      concatenated.size shouldBe 4096
      val remaining: Set[NonEmptySetSpec.CountedElement] = left -- right
      remaining.size shouldBe 1
      remaining.contains(removed) shouldBe false
    }

    it("adds same-type elements through the set's own concatenation, without rebuilding it") {
      val plain    = HashSet.from((1 to 1024).map(NonEmptySetSpec.CountedElement(_)))
      val elements = NonEmptySet.unsafeFrom(plain)
      NonEmptySetSpec.hashCodeCalls.set(0)
      val concatenated: NonEmptySet[NonEmptySetSpec.CountedElement] =
        elements ++ List.empty[NonEmptySetSpec.CountedElement]
      val concat: NonEmptySet[NonEmptySetSpec.CountedElement] =
        elements.concat(List.empty[NonEmptySetSpec.CountedElement])
      NonEmptySetSpec.hashCodeCalls.get shouldBe 0
      (concatenated.toSet eq plain) shouldBe true
      (concat.toSet eq plain) shouldBe true
    }

    it("widens the element type when concatenating, as Set does") {
      val mixed: NonEmptySet[Any] = numbers ++ List("four")
      mixed.size shouldBe 4
    }
  }

  describe("removing") {
    it("returns a plain Set, which may be empty") {
      val minus: Set[Int] = NonEmptySet(1) - 1
      minus shouldBe empty
      numbers.excl(1) shouldBe set.excl(1)
      (numbers -- List(1, 2, 3)) shouldBe empty
      numbers.removedAll(List(1)) shouldBe set.removedAll(List(1))
      numbers.diff(Set(1)) shouldBe set.diff(Set(1))
      (numbers &~ Set(1)) shouldBe (set &~ Set(1))
      numbers.intersect(Set(9)) shouldBe empty
      (numbers & Set(2)) shouldBe Set(2)
    }
  }

  describe("transforming") {
    it("keeps the set non-empty with one result per element") {
      val mapped: NonEmptySet[Int] = numbers.map(_ % 2)
      mapped.toSet shouldBe set.map(_ % 2)
      val indexed: NonEmptySet[(Int, Int)] = numbers.zipWithIndex
      indexed.toSet shouldBe set.zipWithIndex
      val scanned: NonEmptySet[Int] = numbers.scan(0)(_ + _)
      scanned.toSet shouldBe set.scan(0)(_ + _)
      val scannedLeft: NonEmptySet[Int] = numbers.scanLeft(0)(_ + _)
      scannedLeft.toSet shouldBe set.scanLeft(0)(_ + _)
      val scannedRight: NonEmptySet[Int] = numbers.scanRight(0)(_ + _)
      scannedRight.toSet shouldBe set.scanRight(0)(_ + _)
      val seen                     = mutable.Set.empty[Int]
      val tapped: NonEmptySet[Int] = numbers.tapEach(number => seen += number)
      tapped.toSet shouldBe set
      seen.toSet shouldBe set
    }

    it("maps in a for comprehension, keeping the set non-empty") {
      val parities: NonEmptySet[Int] = for (number <- numbers) yield number % 2
      parities.toSet shouldBe Set(0, 1)
    }

    it("flat-maps to non-empty sets into a non-empty set, to others into a Set") {
      val both: NonEmptySet[Int] = numbers.flatMap(number => NonEmptySet(number, -number))
      both.toSet shouldBe set.flatMap(number => Set(number, -number))
      val evens: Set[Int] = numbers.flatMap(number => if (number % 2 == 0) List(number) else Nil)
      evens shouldBe Set(2)
    }

    it("flat-maps and flattens to a wider element type when asked for one, as Set does") {
      val words: NonEmptySet[String]    = NonEmptySet("a", "b")
      val letters: NonEmptyVec[String]  = NonEmptyVec("a", "b")
      val fromSets: NonEmptySet[Any]    = numbers.flatMap(_ => words)
      val fromVectors: NonEmptySet[Any] = numbers.flatMap(_ => letters)
      val fromLists: Set[Any]           = numbers.flatMap(number => List(number))
      val guarded: Set[Any] = for {
        number <- numbers if number > 1
        word   <- words
      } yield word
      val explicit: Set[AnyVal]              = numbers.flatMap[AnyVal](number => List(number))
      val flattened: NonEmptySet[Any]        = NonEmptySet(words).flatten
      val flattenedVectors: NonEmptySet[Any] = NonEmptySet(letters).flatten
      val flattenedExplicitly                = NonEmptySet(words).flatten[Any]
      val explicitlyTyped: NonEmptySet[Any]  = flattenedExplicitly
      // Strict equality has no CanEqual for Any, so compare size and membership.
      fromSets.size shouldBe 2
      fromSets.contains("a") shouldBe true
      fromVectors.size shouldBe 2
      fromLists.size shouldBe 3
      guarded.size shouldBe 2
      explicit.size shouldBe 3
      flattened.contains("b") shouldBe true
      flattenedVectors.contains("b") shouldBe true
      explicitlyTyped.contains("b") shouldBe true
      val narrow                              = numbers.flatMap(_ => words)
      val narrowFlattened                     = NonEmptySet(words).flatten
      val narrowTyped: NonEmptySet[String]    = narrow
      val flattenedTyped: NonEmptySet[String] = narrowFlattened
      narrowTyped.toSet shouldBe Set("a", "b")
      flattenedTyped.toSet shouldBe Set("a", "b")
    }

    it("flat-maps to arrays and strings into a Set, as Set does") {
      val fromArrays: Set[Int] = numbers.flatMap(number => Array(number, -number))
      fromArrays shouldBe set.flatMap(number => Array(number, -number))
      val noneFromArrays: Set[Int] = numbers.flatMap(_ => Array.empty[Int])
      noneFromArrays shouldBe Set.empty[Int]
      val words                  = NonEmptySet("ab", "", "bc")
      val fromStrings: Set[Char] = words.flatMap(identity)
      fromStrings shouldBe Set("ab", "", "bc").flatMap(identity)
      val inferredArrays                  = numbers.flatMap(number => Array(number))
      val inferredStrings                 = words.flatMap(word => word)
      val inferredArraysTyped: Set[Int]   = inferredArrays
      val inferredStringsTyped: Set[Char] = inferredStrings
      inferredArraysTyped shouldBe set
      inferredStringsTyped shouldBe Set('a', 'b', 'c')
    }

    it("flat-maps to a string on some branches and a collection or an array on others, as Set does") {
      val words                     = NonEmptySet("a", "")
      val withList                  = words.flatMap(word => if (word.isEmpty) List('!') else word)
      val withListTyped: Set[Char]  = withList
      val withArray                 = words.flatMap(word => if (word.isEmpty) Array('!') else word)
      val withArrayTyped: Set[Char] = withArray
      val guarded                   = words.withFilter(_ => true).flatMap(word => if (word.isEmpty) List('!') else word)
      val guardedTyped: Set[Char]   = guarded
      withListTyped shouldBe Set("a", "").flatMap(word => if (word.isEmpty) List('!') else word)
      withArrayTyped shouldBe Set('a', '!')
      guardedTyped shouldBe Set('a', '!')
      val arrays                = numbers.flatMap(number => Array(number))
      val arraysTyped: Set[Int] = arrays
      arraysTyped shouldBe set
    }

    it("flat-maps to strings and arrays at a wider type, and to arrays on some branches, as Set does") {
      // Strict equality has no CanEqual for AnyVal: the results are compared here only.
      given CanEqual[AnyVal, AnyVal]       = CanEqual.derived
      val words                            = NonEmptySet("ab", "c")
      val explicitChars                    = words.flatMap[Char](word => word)
      val explicitCharsTyped: Set[Char]    = explicitChars
      val widenedChars: Set[AnyVal]        = words.flatMap(word => word)
      val explicitValues                   = words.flatMap[AnyVal](word => word)
      val explicitValuesTyped: Set[AnyVal] = explicitValues
      explicitCharsTyped shouldBe Set('a', 'b', 'c')
      widenedChars shouldBe Set[AnyVal]('a', 'b', 'c')
      explicitValuesTyped shouldBe widenedChars
      val ints: Array[Int]               = Array(7)
      val widenedArray                   = numbers.flatMap[AnyVal](_ => ints)
      val widenedArrayTyped: Set[AnyVal] = widenedArray
      val expectedArray: Set[AnyVal]     = numbers.flatMap(_ => ints)
      widenedArrayTyped shouldBe set.flatMap[AnyVal](_ => ints)
      expectedArray shouldBe widenedArrayTyped
      val mixed                         = numbers.flatMap(number => if (number > 2) Array(number) else List.empty[Int])
      val mixedTyped: Set[Int]          = mixed
      val mixedValues                   = numbers.flatMap[AnyVal](number => if (number > 2) Array(number) else Nil)
      val mixedValuesTyped: Set[AnyVal] = mixedValues
      mixedTyped shouldBe set.flatMap(number => if (number > 2) Array(number) else List.empty[Int])
      mixedValuesTyped shouldBe Set[AnyVal](3)
    }

    it("picks flatMap's result type with no expected type, in calls and in for comprehensions") {
      val same      = numbers.flatMap(number => NonEmptySet(number))
      val crossKind = numbers.flatMap(number => NonEmptyVec(number))
      val plain     = numbers.flatMap(number => List(number))
      val pairs = for {
        number <- numbers
        letter <- NonEmptySet("a")
      } yield (number, letter)
      val mixedPairs = for {
        number <- numbers
        letter <- NonEmptyVec("a")
      } yield (number, letter)
      val guardedPairs = for {
        number <- numbers if number > 2
        letter <- NonEmptyVec("a")
      } yield (number, letter)
      val flattened                                   = NonEmptySet(NonEmptyVec(1), NonEmptyVec(2)).flatten
      val sameTyped: NonEmptySet[Int]                 = same
      val crossKindTyped: NonEmptySet[Int]            = crossKind
      val plainTyped: Set[Int]                        = plain
      val pairsTyped: NonEmptySet[(Int, String)]      = pairs
      val mixedPairsTyped: NonEmptySet[(Int, String)] = mixedPairs
      val guardedPairsTyped: Set[(Int, String)]       = guardedPairs
      val flattenedTyped: NonEmptySet[Int]            = flattened
      sameTyped.toSet shouldBe set
      crossKindTyped.toSet shouldBe set
      plainTyped shouldBe set
      pairsTyped.toSet shouldBe set.map(number => (number, "a"))
      mixedPairsTyped.toSet shouldBe set.map(number => (number, "a"))
      guardedPairsTyped shouldBe Set((3, "a"))
      flattenedTyped.toSet shouldBe Set(1, 2)
    }

    it("flat-maps to non-empty vectors into a non-empty set") {
      val repeated: NonEmptySet[Int] = numbers.flatMap(number => NonEmptyVec(number, -number, number))
      repeated.toSet shouldBe set.flatMap(number => Vector(number, -number, number))
      val pairs: NonEmptySet[(Int, String)] = for {
        number <- numbers
        letter <- NonEmptyVec("a", "a")
      } yield (number, letter)
      pairs.toSet shouldBe set.map(number => (number, "a"))
    }

    it("flattens non-empty sets into a non-empty set, other collections into a Set") {
      val nested: NonEmptySet[NonEmptySet[Int]] = NonEmptySet(NonEmptySet(1, 2), NonEmptySet(3))
      val flat: NonEmptySet[Int]                = nested.flatten
      flat.toSet shouldBe set
      val fromLists: Set[Int] = NonEmptySet(List(1), Nil).flatten
      fromLists shouldBe Set(1)
    }

    it("flattens non-empty vectors into a non-empty set") {
      val nested: NonEmptySet[NonEmptyVec[Int]] = NonEmptySet(NonEmptyVec(1, 2), NonEmptyVec(2, 3))
      val flat: NonEmptySet[Int]                = nested.flatten
      flat.toSet shouldBe set
    }

    it("flattens non-empty sets of different element types into their common type, as Set does") {
      import NonEmptySetSpec.{ Item, Pen, Sheet }
      val pens: NonEmptySet[Pen]           = NonEmptySet(Pen("blue"))
      val sheets: NonEmptySet[Sheet]       = NonEmptySet(Sheet(4))
      val rows                             = NonEmptySet(pens, sheets)
      val all: NonEmptySet[Item]           = rows.flatten
      val explicitItems                    = rows.flatten[Item]
      val explicitTyped: NonEmptySet[Item] = explicitItems
      val inferred                         = rows.flatten
      val inferredTyped: NonEmptySet[Item] = inferred
      val expected: Set[Item]              = Set(pens.toSet, sheets.toSet).flatten
      all.toSet shouldBe expected
      explicitTyped.toSet shouldBe expected
      inferredTyped.toSet shouldBe expected
    }

    it("transposes as Set does, every column non-empty") {
      val rows: NonEmptySet[NonEmptySet[Int]]    = NonEmptySet(NonEmptySet(1))
      val columns: NonEmptySet[NonEmptySet[Int]] = rows.transpose
      columns.map(_.toSet).toSet shouldBe Set(Set(1))
      val fromLists: Set[NonEmptySet[Int]] = NonEmptySet(List(1, 2)).transpose
      fromLists.map(_.toSet) shouldBe Set(Set(1), Set(2))
      val zeroWidth: Set[NonEmptySet[Int]] = NonEmptySet(List.empty[Int]).transpose
      zeroWidth shouldBe empty
    }

    it("transposes rows given in a set with its own ordering as Set(...) does, where equal rows are one row") {
      val first  = NonEmptySet.unsafeFrom(ListSet(1, 2))
      val second = NonEmptySet.unsafeFrom(ListSet(2, 1))
      val byHead = TreeSet(first, second)(using Ordering.by[NonEmptySet[Int], Int](_.head))
      byHead.size shouldBe 2
      val rows = NonEmptySet.unsafeFrom(byHead)
      rows.size shouldBe 1
      rows.transpose.map(_.toSet).toSet shouldBe Set(Set(1, 2), Set(2, 1)).transpose
      val wide = NonEmptySet(NonEmptySet(1, 2), NonEmptySet(3, 4))
      wide.transpose.map(_.toSet).toSet shouldBe Set(Set(1, 2), Set(3, 4)).transpose
    }

    it("flattens and transposes rows of either non-empty kind, or both, as Set does with any rows") {
      val ofVectors                                     = NonEmptySet(NonEmptyVec(1, 2)).transpose
      val ofVectorsTyped: NonEmptySet[NonEmptySet[Int]] = ofVectors
      ofVectorsTyped.map(_.toSet).toSet shouldBe Set(Vector(1, 2)).transpose
      val bothKinds                                          = NonEmptySet(NonEmptySet(1, 2), NonEmptyVec(3, 4))
      val bothTransposed                                     = bothKinds.transpose
      val bothTransposedTyped: NonEmptySet[NonEmptySet[Int]] = bothTransposed
      bothTransposedTyped.map(_.toSet).toSet shouldBe Set[Iterable[Int]](Set(1, 2), Vector(3, 4)).transpose
      val bothFlattened                        = bothKinds.flatten
      val bothFlattenedTyped: NonEmptySet[Int] = bothFlattened
      bothFlattenedTyped.toSet shouldBe Set(1, 2, 3, 4)
    }

    it("transposes to a given or wider element type, and rows of different element types, as Set does") {
      // Strict equality has no CanEqual for AnyVal: the results are compared here only.
      given CanEqual[AnyVal, AnyVal] = CanEqual.derived
      import NonEmptySetSpec.{ Item, Pen, Sheet }
      val rows: NonEmptySet[NonEmptySet[Int]]                   = NonEmptySet(NonEmptySet(1, 2))
      val explicitInts                                          = rows.transpose[Int]
      val explicitIntsTyped: NonEmptySet[NonEmptySet[Int]]      = explicitInts
      val explicitValues                                        = rows.transpose[AnyVal]
      val explicitValuesTyped: NonEmptySet[NonEmptySet[AnyVal]] = explicitValues
      val expectedValues: NonEmptySet[NonEmptySet[AnyVal]]      = rows.transpose
      explicitIntsTyped.map(_.toSet).toSet shouldBe Set(Set(1), Set(2))
      explicitValuesTyped.map(_.toSet).toSet shouldBe Set(Set[AnyVal](1), Set[AnyVal](2))
      expectedValues.map(_.toSet).toSet shouldBe Set(Set[AnyVal](1), Set[AnyVal](2))
      val pens: NonEmptySet[Pen]                     = NonEmptySet(Pen("blue"))
      val sheets: NonEmptySet[Sheet]                 = NonEmptySet(Sheet(4))
      val items                                      = NonEmptySet(pens, sheets).transpose
      val itemsTyped: NonEmptySet[NonEmptySet[Item]] = items
      itemsTyped.map(_.toSet).toSet shouldBe Set(Set[Item](Pen("blue"), Sheet(4)))
    }

    it("takes named arguments in Set's spelling, reaching its own members, not a deprecated extension") {
      val mapped                        = numbers.map(f = _ + 1)
      val mappedTyped: NonEmptySet[Int] = mapped
      mappedTyped.toSet shouldBe set.map(f = _ + 1)
      numbers.filter(pred = _ > 1) shouldBe set.filter(pred = _ > 1)
      numbers.foldLeft(z = 0)(op = _ + _) shouldBe set.foldLeft(z = 0)(op = _ + _)
      numbers.contains(elem = 2) shouldBe set.contains(elem = 2)
      numbers.max(using ord = Ordering.Int.reverse) shouldBe set.max(using ord = Ordering.Int.reverse)
      compiletime.testing
        .typeCheckErrors("NonEmptySet(1, 2).reduceOption(f = (left: Int, right: Int) => left + right)")
        .map(_.message)
        .mkString("\n") should include("use reduce")
    }

    it("goes where the standard library takes an IterableOnce, and is taken where this type takes one") {
      val others: NonEmptySet[Int] = NonEmptySet(7, 8)
      Set(1).flatMap(_ => others) shouldBe Set(7, 8)
      List(others, others).flatten shouldBe List(7, 8, 7, 8)
      (Set(0) ++ others) shouldBe Set(0, 7, 8)
      Set.from(others) shouldBe Set(7, 8)
      (for { number <- Set(1, 2); other <- others } yield number * other) shouldBe Set(7, 8, 14, 16)
      val joined                        = numbers ++ others
      val joinedTyped: NonEmptySet[Int] = joined
      joinedTyped.toSet shouldBe set ++ Set(7, 8)
      val removed: Set[Int] = numbers -- NonEmptySet(1, 2)
      removed shouldBe Set(3)
    }

    it("takes an immutable array wherever it takes an array, alone or on some branches, as Set does") {
      val frozen                       = IArray(7, 8)
      val flag                         = numbers.contains(1)
      val flatMapped                   = numbers.flatMap(_ => frozen)
      val flatMappedTyped: Set[Int]    = flatMapped
      val guarded                      = for { number <- numbers if number > 2; copy <- frozen } yield copy
      val guardedTyped: Set[Int]       = guarded
      val zipped                       = numbers.zip(if (flag) frozen else List(2))
      val zippedTyped: Set[(Int, Int)] = zipped
      flatMappedTyped shouldBe set.flatMap(_ => frozen)
      guardedTyped shouldBe (for { number <- set if number > 2; copy <- frozen } yield copy)
      zippedTyped shouldBe set.zip(if (flag) frozen else List(2))
    }

    it("zips with an array or a string on some branches into a Set, as Set does") {
      val flag                               = numbers.contains(1)
      val withArray                          = numbers.zip(if (flag) Array(7) else List(8))
      val withArrayTyped: Set[(Int, Int)]    = withArray
      val withString                         = NonEmptySet('x').zip(if (flag) "az" else List('b'))
      val withStringTyped: Set[(Char, Char)] = withString
      withArrayTyped shouldBe set.zip(if (flag) Array(7) else List(8))
      withStringTyped shouldBe Set(('x', 'a'))
    }

    it("zips with a non-empty collection into a non-empty set, with others into a Set") {
      val withSet: NonEmptySet[(Int, String)] = NonEmptySet(1).zip(NonEmptySet("a"))
      withSet.toSet shouldBe Set((1, "a"))
      val withVector: NonEmptySet[(Int, String)] = NonEmptySet(1).zip(NonEmptyVec("a", "b"))
      withVector.toSet shouldBe Set((1, "a"))
      val withList: Set[(Int, String)] = numbers.zip(List.empty[String])
      withList shouldBe empty
      val withAll: NonEmptySet[(Int, String)] = NonEmptySet(1).zipAll(List("a", "b"), 0, "-")
      withAll.toSet shouldBe Set((1, "a"), (0, "b"))
    }

    it("unzips into non-empty sets") {
      val (numbersPart, lettersPart)           = NonEmptySet((1, "a"), (2, "b")).unzip
      val unzippedNumbers: NonEmptySet[Int]    = numbersPart
      val unzippedLetters: NonEmptySet[String] = lettersPart
      unzippedNumbers.toSet shouldBe Set(1, 2)
      unzippedLetters.toSet shouldBe Set("a", "b")
      val (first, second, third)       = NonEmptySet((1, "a", true)).unzip3
      val firsts: NonEmptySet[Int]     = first
      val seconds: NonEmptySet[String] = second
      val thirds: NonEmptySet[Boolean] = third
      (firsts.head, seconds.head, thirds.head) shouldBe (1, "a", true)
    }

    it("collects into a Set") {
      val collected: Set[Int] = numbers.collect { case number if number > 1 => number }
      collected shouldBe Set(2, 3)
    }
  }

  describe("grouping") {
    it("keeps every group and window non-empty") {
      val byParity: Map[Int, NonEmptySet[Int]] = numbers.groupBy(_ % 2)
      byParity.view.mapValues(_.toSet).toMap shouldBe set.groupBy(_ % 2)
      val mapped: Map[Int, NonEmptySet[String]] = numbers.groupMap(_ % 2)(_.toString)
      mapped.view.mapValues(_.toSet).toMap shouldBe set.groupMap(_ % 2)(_.toString)
      numbers.groupMapReduce(_ % 2)(identity)(_ + _) shouldBe set.groupMapReduce(_ % 2)(identity)(_ + _)
      val grouped: Iterator[NonEmptySet[Int]] = numbers.grouped(2)
      grouped.map(_.toSet).toVector shouldBe set.grouped(2).toVector
      val sliding: Iterator[NonEmptySet[Int]] = numbers.sliding(2)
      sliding.map(_.toSet).toVector shouldBe set.sliding(2).toVector
      val stepped: Iterator[NonEmptySet[Int]] = numbers.sliding(1, 2)
      stepped.map(_.toSet).toVector shouldBe set.sliding(1, 2).toVector
    }

    it("yields plain Sets where Set yields an empty one") {
      val subsets: Iterator[Set[Int]] = numbers.subsets()
      subsets.toSet shouldBe set.subsets().toSet
      val ofSize: Iterator[Set[Int]] = numbers.subsets(0)
      ofSize.toVector shouldBe Vector(Set.empty[Int])
      val tails: Iterator[Set[Int]] = numbers.tails
      tails.toVector shouldBe set.tails.toVector
      val inits: Iterator[Set[Int]] = numbers.inits
      inits.toVector shouldBe set.inits.toVector
    }
  }

  describe("selecting") {
    it("returns a plain Set, which may be empty") {
      val nothing: Set[Int] = numbers.filter(_ > 9)
      nothing shouldBe empty
      numbers.filterNot(_ == 3) shouldBe Set(1, 2)
      val guarded: Set[Int] = for (number <- numbers if number > 1) yield number
      guarded shouldBe Set(2, 3)
      numbers.partition(_ > 1) shouldBe set.partition(_ > 1)
      numbers.partitionMap(number => if (number > 1) Left(number) else Right(number.toString)) shouldBe
        set.partitionMap(number => if (number > 1) Left(number) else Right(number.toString))
      numbers.span(_ > 0) shouldBe set.span(_ > 0)
      numbers.splitAt(1) shouldBe set.splitAt(1)
      numbers.take(1) shouldBe set.take(1)
      numbers.takeRight(1) shouldBe set.takeRight(1)
      numbers.takeWhile(_ > 0) shouldBe set
      numbers.drop(3) shouldBe empty
      numbers.dropRight(1) shouldBe set.dropRight(1)
      numbers.dropWhile(_ > 0) shouldBe empty
      numbers.slice(0, 2) shouldBe set.slice(0, 2)
      NonEmptySet(1).tail shouldBe empty
      NonEmptySet(1).init shouldBe empty
    }
  }

  describe("for comprehensions with a guard") {
    it("filters, then generates from any collection, non-empty or not, into a plain Set") {
      val sums: Set[Int] = for {
        number <- numbers if number > 2
        offset <- NonEmptySet(10, 20)
      } yield number + offset
      sums shouldBe Set(13, 23)
      val fromList: Set[Int] = for {
        number <- numbers if number > 2
        offset <- List(10)
      } yield number + offset
      fromList shouldBe Set(13)
      val fromVector: Set[Int] = for {
        number <- numbers if number > 2
        offset <- NonEmptyVec(10, 20, 10)
      } yield number + offset
      fromVector shouldBe Set(13, 23)
      val twoGuards: Set[Int] =
        for (
          number <- numbers if number > 1
          if number < 3
        ) yield number
      twoGuards shouldBe Set(2)
      val seen = mutable.Set.empty[Int]
      for (number <- numbers if number < 3) seen += number
      seen.toSet shouldBe Set(1, 2)
    }

    it("is a standard WithFilter over Set, and serializes as the standard one does") {
      val positives: scala.collection.WithFilter[Int, Set] = numbers.withFilter(_ > 1)
      positives.map(identity) shouldBe Set(2, 3)
      SerializationRoundTrip(numbers.withFilter(_ > 1).withFilter(_ < 3)).map(identity) shouldBe Set(2)
      SerializationRoundTrip(set.withFilter(_ > 1)).map(identity) shouldBe Set(2, 3)
    }

    it("generates from arrays and strings after a guard, as Set does") {
      val fromArray: Set[Int] = for {
        number <- numbers if number > 2
        signed <- Array(number, -number)
      } yield signed
      fromArray shouldBe Set(3, -3)
      val fromString: Set[Char] = for {
        word   <- NonEmptySet("ab", "c") if word.length > 1
        letter <- word
      } yield letter
      fromString shouldBe Set('a', 'b')
      val inferred = for {
        number <- numbers if number > 2
        copy   <- Array(number)
      } yield copy
      val inferredTyped: Set[Int] = inferred
      inferredTyped shouldBe Set(3)
    }

    it("generates from strings at a wider element type, and from arrays on some branches, after a guard") {
      // Strict equality has no CanEqual for AnyVal: the results are compared here only.
      given CanEqual[AnyVal, AnyVal] = CanEqual.derived
      val widenedChars: Set[AnyVal] = for {
        word   <- NonEmptySet("ab", "c") if word.length > 1
        letter <- word
      } yield letter
      widenedChars shouldBe Set[AnyVal]('a', 'b')
      val explicitChars: Set[Char] = NonEmptySet("ab", "c").withFilter(_.length > 1).flatMap[Char](word => word)
      explicitChars shouldBe Set('a', 'b')
      val ints: Array[Int]               = Array(7)
      val widenedArray                   = numbers.withFilter(_ > 2).flatMap[AnyVal](_ => ints)
      val widenedArrayTyped: Set[AnyVal] = widenedArray
      widenedArrayTyped shouldBe Set[AnyVal](7)

      val mixed = numbers.withFilter(_ > 1).flatMap(number => if (number > 2) Array(number) else List(-number))

      val mixedTyped: Set[Int] = mixed
      mixedTyped shouldBe Set(3, -2)
    }
  }

  describe("folding and reducing") {
    it("answers without an Option") {
      numbers.fold(0)(_ + _) shouldBe 6
      numbers.foldLeft(0)(_ + _) shouldBe 6
      numbers.foldRight(0)(_ + _) shouldBe 6
      numbers.reduce(_ + _) shouldBe 6
      numbers.reduceLeft(_ + _) shouldBe 6
      numbers.reduceRight(_ + _) shouldBe 6
      numbers.max shouldBe 3
      numbers.min shouldBe 1
      numbers.maxBy(number => -number) shouldBe 1
      numbers.minBy(number => -number) shouldBe 3
      numbers.sum shouldBe 6
      numbers.product shouldBe 6
    }
  }

  describe("explicit context arguments") {
    it("are passed with using, as the standard collections take them under Scala 3") {
      val descending = Ordering.Int.reverse
      numbers.max(using descending) shouldBe set.max(using descending)
      numbers.min(using descending) shouldBe set.min(using descending)
      numbers.maxBy(number => number % 3)(using descending) shouldBe set.maxBy(number => number % 3)(using descending)
      numbers.minBy(number => number % 3)(using descending) shouldBe set.minBy(number => number % 3)(using descending)
      numbers.sum(using Numeric.IntIsIntegral) shouldBe set.sum(using Numeric.IntIsIntegral)
    }
  }

  describe("querying") {
    it("answers as Set does") {
      numbers.count(_ > 1) shouldBe 2
      numbers.exists(_ == 2) shouldBe true
      numbers.forall(_ > 0) shouldBe true
      numbers.find(_ > 2) shouldBe Some(3)
      numbers.collectFirst { case number if number > 2 => number * 10 } shouldBe Some(30)
      val seen = mutable.Set.empty[Int]
      numbers.foreach(number => seen += number)
      seen.toSet shouldBe set
      NonEmptySet(1).corresponds(List(2))(_ < _) shouldBe true
    }
  }

  describe("rendering and copying") {
    it("renders and copies as Set does") {
      NonEmptySet(1).mkString shouldBe "1"
      NonEmptySet(1).mkString(",") shouldBe "1"
      NonEmptySet(1).mkString("[", ",", "]") shouldBe "[1]"
      val builder = new mutable.StringBuilder
      (NonEmptySet(1).addString(builder) eq builder) shouldBe true
      builder.toString shouldBe "1"
      NonEmptySet(1).addString(new mutable.StringBuilder, "-").toString shouldBe "1"
      NonEmptySet(1).addString(new mutable.StringBuilder, "<", "-", ">").toString shouldBe "<1>"
      val destination = Array.fill(4)(0)
      numbers.copyToArray(destination) shouldBe 3
      numbers.copyToArray(destination, 3) shouldBe 1
      numbers.copyToArray(destination, 0, 1) shouldBe 1
      destination.toSet.subsetOf(set) shouldBe true
    }
  }

  describe("as a predicate on elements") {
    it("composes as Set does") {
      numbers.andThen(contained => if (contained) "in" else "out")(2) shouldBe "in"
      numbers.compose((text: String) => text.length)("abc") shouldBe true
    }
  }
}

object NonEmptySetSpec {

  /** Every `CountedElement#hashCode` call, which tells a concatenation that keeps the set from one that rebuilds it. */
  private val hashCodeCalls = new AtomicInteger(0)

  private final class CountedElement(val value: Int) {

    override def hashCode: Int = {
      hashCodeCalls.incrementAndGet()
      value
    }

    override def equals(other: Any): Boolean = other match {
      case element: CountedElement => element.value == value
      case _                       => false
    }
  }

  /** Element types for rows of different types under one supertype. */
  private sealed trait Item derives CanEqual

  private final case class Pen(color: String) extends Item

  private final case class Sheet(size: Int) extends Item
}
