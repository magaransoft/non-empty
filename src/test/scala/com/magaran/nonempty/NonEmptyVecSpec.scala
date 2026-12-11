package com.magaran.nonempty

import scala.collection.mutable
import scala.collection.Searching.Found

import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

/** Every extension method answers what the same `Vector` method answers. Each result is ascribed its type, so the
  * spec pins the result types too: `NonEmptyVec` where an element is guaranteed, a plain `Vector` where none is.
  */
class NonEmptyVecSpec extends AnyFunSpec with Matchers {

  private val vector: Vector[Int]       = Vector(3, 1, 2, 3)
  private val numbers: NonEmptyVec[Int] = NonEmptyVec(3, 1, 2, 3)

  describe("construction") {
    it("builds from an element and more") {
      NonEmptyVec(3, 1, 2, 3).toVector shouldBe vector
      NonEmptyVec(7).toVector shouldBe Vector(7)
    }

    it("parses a non-empty collection, reusing a Vector") {
      NonEmptyVec.parse(List(1, 2)).map(_.toVector) shouldBe Some(Vector(1, 2))
      NonEmptyVec.parse(vector).exists(_.toVector eq vector) shouldBe true
    }

    it("parses an empty collection to None") {
      NonEmptyVec.parse(Vector.empty[Int]) shouldBe None
      NonEmptyVec.parse(Iterator.empty[Int]) shouldBe None
    }

    it("builds unchecked from a non-empty collection, reusing a Vector") {
      NonEmptyVec.unsafeFrom(List(1, 2)).toVector shouldBe Vector(1, 2)
      (NonEmptyVec.unsafeFrom(vector).toVector eq vector) shouldBe true
    }

    it("refuses an empty collection when built unchecked") {
      val thrown = the[IllegalArgumentException] thrownBy NonEmptyVec.unsafeFrom(List.empty[Int])
      thrown.getMessage should include("at least one required")
    }

    it("indexes the vector it builds when applied right away, not the element it was built from") {
      val inner = NonEmptyVec(7, 8)
      NonEmptyVec(inner)(0) shouldBe inner
      an[IndexOutOfBoundsException] should be thrownBy NonEmptyVec(inner)(1)
    }
  }

  describe("equality") {
    it("compares two non-empty vectors element by element") {
      (NonEmptyVec(1, 2) == NonEmptyVec(1, 2)) shouldBe true
      (NonEmptyVec(1, 2) == NonEmptyVec(2, 1)) shouldBe false
      (NonEmptyVec("a") != NonEmptyVec("b")) shouldBe true
    }
  }

  describe("leaving the type") {
    it("gives back the very Vector it wraps") {
      val plain: Vector[Int] = numbers.toVector
      plain shouldBe vector
      (NonEmptyVec.unsafeFrom(vector).toVector eq vector) shouldBe true
    }

    it("converts to the non-empty List and Set") {
      val list: ::[Int] = numbers.toList
      list shouldBe List(3, 1, 2, 3)
      val set: NonEmptySet[Int] = numbers.toSet
      set.toSet shouldBe Set(1, 2, 3)
      val widened: NonEmptySet[Any] = numbers.toSet[Any]
      widened.size shouldBe 3
    }

    it("converts to the other collections as Vector does") {
      val sequence: Vector[Int] = numbers.toSeq
      sequence shouldBe vector
      numbers.toIndexedSeq shouldBe vector.toIndexedSeq
      numbers.toArray.toVector shouldBe vector
      numbers.toBuffer shouldBe mutable.Buffer(3, 1, 2, 3)
      NonEmptyVec((1, "a"), (2, "b")).toMap shouldBe Map(1 -> "a", 2 -> "b")
      numbers.to(List) shouldBe vector.toList
      numbers.iterator.toVector shouldBe vector
      numbers.reverseIterator.toVector shouldBe vector.reverse
      numbers.view.map(_ * 2).toVector shouldBe vector.map(_ * 2)
      numbers.stepper.estimateSize shouldBe 4
    }

    it("zips lazily, building a Vector") {
      val sums: Vector[Int] = numbers.lazyZip(List(10, 20)).map(_ + _)
      sums shouldBe Vector(13, 21)
    }
  }

  describe("element access and size") {
    it("answers as Vector does") {
      numbers(1) shouldBe 1
      numbers.head shouldBe 3
      numbers.last shouldBe 3
      numbers.length shouldBe 4
      numbers.size shouldBe 4
      numbers.knownSize shouldBe vector.knownSize
      numbers.lengthCompare(3) shouldBe vector.lengthCompare(3)
      numbers.lengthCompare(List(1, 2, 3, 4, 5)) shouldBe vector.lengthCompare(List(1, 2, 3, 4, 5))
      (numbers.lengthIs > 3) shouldBe true
      numbers.sizeCompare(5) shouldBe vector.sizeCompare(5)
      numbers.sizeCompare(List(1, 2, 3, 4)) shouldBe 0
      (numbers.sizeIs <= 4) shouldBe true
      numbers.indices shouldBe vector.indices
      numbers.isDefinedAt(3) shouldBe true
      numbers.isDefinedAt(4) shouldBe false
      numbers.lift(2) shouldBe Some(2)
      numbers.lift(9) shouldBe None
    }
  }

  describe("growing and updating") {
    it("keeps the vector non-empty") {
      val appended: NonEmptyVec[Int] = numbers.appended(4)
      appended.toVector shouldBe vector.appended(4)
      val appendedOperator: NonEmptyVec[Int] = numbers :+ 4
      appendedOperator.toVector shouldBe (vector :+ 4)
      val prepended: NonEmptyVec[Int] = numbers.prepended(0)
      prepended.toVector shouldBe vector.prepended(0)
      val prependedOperator: NonEmptyVec[Int] = 0 +: numbers
      prependedOperator.toVector shouldBe (0 +: vector)
      val appendedAll: NonEmptyVec[Int] = numbers.appendedAll(List(4, 5))
      appendedAll.toVector shouldBe vector.appendedAll(List(4, 5))
      val appendedAllOperator: NonEmptyVec[Int] = numbers :++ List(4)
      appendedAllOperator.toVector shouldBe (vector :++ List(4))
      val concatenated: NonEmptyVec[Int] = numbers ++ Nil
      concatenated.toVector shouldBe vector
      val concat: NonEmptyVec[Int] = numbers.concat(List(4))
      concat.toVector shouldBe vector.concat(List(4))
      val prependedAll: NonEmptyVec[Int] = numbers.prependedAll(List(0))
      prependedAll.toVector shouldBe vector.prependedAll(List(0))
      val prependedAllOperator: NonEmptyVec[Int] = List(0, 0) ++: numbers
      prependedAllOperator.toVector shouldBe (List(0, 0) ++: vector)
      val padded: NonEmptyVec[Int] = numbers.padTo(6, 0)
      padded.toVector shouldBe vector.padTo(6, 0)
      val updated: NonEmptyVec[Int] = numbers.updated(0, 9)
      updated.toVector shouldBe vector.updated(0, 9)
    }

    it("widens the element type as Vector does") {
      val prepended: NonEmptyVec[Any] = "zero" +: numbers
      prepended.head.toString shouldBe "zero"
      val appended: NonEmptyVec[Any] = numbers :+ "four"
      appended.last.toString shouldBe "four"
      val prependedAll: NonEmptyVec[Any] = List("zero") ++: numbers
      prependedAll.head.toString shouldBe "zero"
    }

    it("returns a Vector when patching, which can remove every element") {
      val patched: Vector[Int] = numbers.patch(0, Nil, 4)
      patched shouldBe empty
    }

    it("patches in a replacement that is an array or a string on some branches, as Vector does") {
      val flag                          = numbers.head > 0
      val mixed                         = numbers.patch(0, if (flag) Array(7) else List(8), 1)
      val mixedTyped: Vector[Int]       = mixed
      val letters                       = NonEmptyVec('a', 'b')
      val withString                    = letters.patch(0, if (flag) "xy" else List('z'), 1)
      val withStringTyped: Vector[Char] = withString
      mixedTyped shouldBe vector.patch(0, if (flag) Array(7) else List(8), 1)
      withStringTyped shouldBe Vector('a', 'b').patch(0, if (flag) "xy" else List('z'), 1)
    }

    it("stays non-empty when patching in a non-empty vector or set, whose elements are all inserted") {
      val replaced                        = NonEmptyVec(1, 2).patch(0, NonEmptyVec(9), 2)
      val replacedTyped: NonEmptyVec[Int] = replaced
      replacedTyped.toVector shouldBe Vector(9)
      val fromSet: NonEmptyVec[Int] = numbers.patch(1, NonEmptySet(7), 1)
      fromSet.toVector shouldBe vector.patch(1, Set(7), 1)
      for {
        from     <- List(-3, 0, 2, 4, 9)
        replaced <- List(-1, 0, 2, 4, 9)
      } {
        numbers.patch(from, NonEmptyVec(7, 8), replaced).toVector shouldBe vector.patch(from, Vector(7, 8), replaced)
      }
    }
  }

  describe("transforming") {
    it("keeps the vector non-empty with one result per element, or a reordering") {
      val mapped: NonEmptyVec[Int] = numbers.map(_ * 10)
      mapped.toVector shouldBe vector.map(_ * 10)
      val distinct: NonEmptyVec[Int] = numbers.distinct
      distinct.toVector shouldBe vector.distinct
      val distinctBy: NonEmptyVec[Int] = numbers.distinctBy(_ % 2)
      distinctBy.toVector shouldBe vector.distinctBy(_ % 2)
      val reversed: NonEmptyVec[Int] = numbers.reverse
      reversed.toVector shouldBe vector.reverse
      val sorted: NonEmptyVec[Int] = numbers.sorted
      sorted.toVector shouldBe vector.sorted
      val sortedBy: NonEmptyVec[Int] = numbers.sortBy(number => -number)
      sortedBy.toVector shouldBe vector.sortBy(number => -number)
      val sortedWith: NonEmptyVec[Int] = numbers.sortWith(_ > _)
      sortedWith.toVector shouldBe vector.sortWith(_ > _)
      val indexed: NonEmptyVec[(Int, Int)] = numbers.zipWithIndex
      indexed.toVector shouldBe vector.zipWithIndex
      val scanned: NonEmptyVec[Int] = numbers.scan(0)(_ + _)
      scanned.toVector shouldBe vector.scan(0)(_ + _)
      val scannedLeft: NonEmptyVec[String] = numbers.scanLeft("")(_ + _)
      scannedLeft.toVector shouldBe vector.scanLeft("")(_ + _)
      val scannedRight: NonEmptyVec[String] = numbers.scanRight("")(_.toString + _)
      scannedRight.toVector shouldBe vector.scanRight("")(_.toString + _)
      val seen                     = mutable.ArrayBuffer.empty[Int]
      val tapped: NonEmptyVec[Int] = numbers.tapEach(number => seen += number)
      tapped.toVector shouldBe vector
      seen.toVector shouldBe vector
    }

    it("maps in a for comprehension, keeping the vector non-empty") {
      val doubled: NonEmptyVec[Int] = for (number <- numbers) yield number * 2
      doubled.toVector shouldBe vector.map(_ * 2)
      val pairs: NonEmptyVec[(Int, String)] = for {
        number <- numbers
        letter <- NonEmptyVec("a", "b")
      } yield (number, letter)
      pairs.length shouldBe 8
    }

    it("flat-maps to non-empty vectors into a non-empty vector") {
      val doubled: NonEmptyVec[Int] = numbers.flatMap(number => NonEmptyVec(number, number))
      doubled.toVector shouldBe vector.flatMap(number => Vector(number, number))
    }

    it("flat-maps to non-empty sets into a non-empty vector, in order") {
      val signed: NonEmptyVec[Int] = numbers.flatMap(number => NonEmptySet(number, -number))
      signed.toVector shouldBe vector.flatMap(number => Set(number, -number))
      val pairs: NonEmptyVec[(Int, String)] = for {
        number <- numbers
        letter <- NonEmptySet("a")
      } yield (number, letter)
      pairs.toVector shouldBe vector.map(number => (number, "a"))
    }

    it("flat-maps to collections that may be empty into a Vector") {
      val evens: Vector[Int] = numbers.flatMap(number => if (number % 2 == 0) List(number) else Nil)
      evens shouldBe Vector(2)
    }

    it("flat-maps and flattens to a wider element type when asked for one, as Vector does") {
      val words: NonEmptySet[String]    = NonEmptySet("a", "b")
      val letters: NonEmptyVec[String]  = NonEmptyVec("a", "b")
      val fromSets: NonEmptyVec[Any]    = numbers.flatMap(_ => words)
      val fromVectors: NonEmptyVec[Any] = numbers.flatMap(_ => letters)
      val fromLists: Vector[Any]        = numbers.flatMap(number => List(number))
      val guarded: Vector[Any] = for {
        number <- numbers if number > 2
        word   <- words
      } yield word
      val explicit: Vector[AnyVal]        = numbers.flatMap[AnyVal](number => List(number))
      val flattened: NonEmptyVec[Any]     = NonEmptyVec(letters).flatten[Any]
      val flattenedSets: NonEmptyVec[Any] = NonEmptyVec(words).flatten[Any]
      fromSets.size shouldBe 8
      fromVectors.size shouldBe 8
      fromLists.size shouldBe 4
      guarded.size shouldBe 4
      explicit.size shouldBe 4
      flattened.contains("b") shouldBe true
      flattenedSets.contains("b") shouldBe true
      val narrow                              = numbers.flatMap(_ => words)
      val narrowFlattened                     = NonEmptyVec(words).flatten
      val narrowTyped: NonEmptyVec[String]    = narrow
      val flattenedTyped: NonEmptyVec[String] = narrowFlattened
      narrowTyped.size shouldBe 8
      flattenedTyped.size shouldBe 2
    }

    it("flat-maps to arrays and strings into a Vector, as Vector does") {
      val fromArrays: Vector[Int] = numbers.flatMap(number => Array(number, number))
      fromArrays shouldBe vector.flatMap(number => Array(number, number))
      val noneFromArrays: Vector[Int] = numbers.flatMap(_ => Array.empty[Int])
      noneFromArrays shouldBe Vector.empty[Int]
      val words                     = NonEmptyVec("ab", "", "c")
      val fromStrings: Vector[Char] = words.flatMap(identity)
      fromStrings shouldBe Vector("ab", "", "c").flatMap(identity)
      val inferredArrays                     = numbers.flatMap(number => Array(number))
      val inferredStrings                    = words.flatMap(word => word)
      val inferredArraysTyped: Vector[Int]   = inferredArrays
      val inferredStringsTyped: Vector[Char] = inferredStrings
      inferredArraysTyped shouldBe vector
      inferredStringsTyped shouldBe Vector('a', 'b', 'c')
    }

    it("flat-maps to a string on some branches and a collection or an array on others, as Vector does") {
      val words                        = NonEmptyVec("a", "")
      val withList                     = words.flatMap(word => if (word.isEmpty) List('!') else word)
      val withListTyped: Vector[Char]  = withList
      val withArray                    = words.flatMap(word => if (word.isEmpty) Array('!') else word)
      val withArrayTyped: Vector[Char] = withArray
      val guarded =
        words.withFilter(_ => true).flatMap(word => if (word.isEmpty) List('!') else word)
      val guardedTyped: Vector[Char] = guarded
      withListTyped shouldBe Vector("a", "").flatMap(word => if (word.isEmpty) List('!') else word)
      withArrayTyped shouldBe Vector('a', '!')
      guardedTyped shouldBe Vector('a', '!')
      val arrays                   = numbers.flatMap(number => Array(number))
      val arraysTyped: Vector[Int] = arrays
      arraysTyped shouldBe vector
    }

    it("flat-maps to strings and arrays at a wider type, and to arrays on some branches, as Vector does") {
      // Strict equality has no CanEqual for AnyVal: the results are compared here only.
      given CanEqual[AnyVal, AnyVal]          = CanEqual.derived
      val words                               = NonEmptyVec("ab", "c")
      val explicitChars                       = words.flatMap[Char](word => word)
      val explicitCharsTyped: Vector[Char]    = explicitChars
      val widenedChars: Vector[AnyVal]        = words.flatMap(word => word)
      val explicitValues                      = words.flatMap[AnyVal](word => word)
      val explicitValuesTyped: Vector[AnyVal] = explicitValues
      explicitCharsTyped shouldBe Vector('a', 'b', 'c')
      widenedChars shouldBe Vector[AnyVal]('a', 'b', 'c')
      explicitValuesTyped shouldBe widenedChars
      val ints: Array[Int]                  = Array(7)
      val widenedArray                      = numbers.flatMap[AnyVal](_ => ints)
      val widenedArrayTyped: Vector[AnyVal] = widenedArray
      val expectedArray: Vector[AnyVal]     = numbers.flatMap(_ => ints)
      widenedArrayTyped shouldBe vector.flatMap[AnyVal](_ => ints)
      expectedArray shouldBe widenedArrayTyped

      val mixed = numbers.flatMap(number => if (number > 2) Array(number) else List.empty[Int])

      val mixedTyped: Vector[Int]          = mixed
      val mixedValues                      = numbers.flatMap[AnyVal](number => if (number > 2) Array(number) else Nil)
      val mixedValuesTyped: Vector[AnyVal] = mixedValues
      mixedTyped shouldBe vector.flatMap(number => if (number > 2) Array(number) else List.empty[Int])
      mixedValuesTyped shouldBe Vector[AnyVal](3, 3)
    }

    it("picks flatMap's result type with no expected type, in calls and in for comprehensions") {
      val same      = numbers.flatMap(number => NonEmptyVec(number))
      val crossKind = numbers.flatMap(number => NonEmptySet(number))
      val plain     = numbers.flatMap(number => List(number))
      val pairs = for {
        number <- numbers
        letter <- NonEmptyVec("a")
      } yield (number, letter)
      val mixedPairs = for {
        number <- numbers
        letter <- NonEmptySet("a")
      } yield (number, letter)
      val guardedPairs = for {
        number <- numbers if number > 2
        letter <- NonEmptySet("a")
      } yield (number, letter)
      val flattened                                   = NonEmptyVec(NonEmptySet(1), NonEmptySet(2)).flatten
      val sameTyped: NonEmptyVec[Int]                 = same
      val crossKindTyped: NonEmptyVec[Int]            = crossKind
      val plainTyped: Vector[Int]                     = plain
      val pairsTyped: NonEmptyVec[(Int, String)]      = pairs
      val mixedPairsTyped: NonEmptyVec[(Int, String)] = mixedPairs
      val guardedPairsTyped: Vector[(Int, String)]    = guardedPairs
      val flattenedTyped: NonEmptyVec[Int]            = flattened
      sameTyped.toVector shouldBe vector
      crossKindTyped.toVector shouldBe vector
      plainTyped shouldBe vector
      pairsTyped.toVector shouldBe vector.map(number => (number, "a"))
      mixedPairsTyped.toVector shouldBe vector.map(number => (number, "a"))
      guardedPairsTyped shouldBe Vector((3, "a"), (3, "a"))
      flattenedTyped.toVector shouldBe Vector(1, 2)
    }

    it("flattens non-empty vectors into a non-empty vector, other collections into a Vector") {
      val nested: NonEmptyVec[NonEmptyVec[Int]] = NonEmptyVec(NonEmptyVec(1, 2), NonEmptyVec(3))
      val flat: NonEmptyVec[Int]                = nested.flatten
      flat.toVector shouldBe Vector(1, 2, 3)
      val fromLists: Vector[Int] = NonEmptyVec(List(1), Nil).flatten
      fromLists shouldBe Vector(1)
    }

    it("flattens non-empty sets into a non-empty vector") {
      val nested: NonEmptyVec[NonEmptySet[Int]] = NonEmptyVec(NonEmptySet(1), NonEmptySet(2), NonEmptySet(1))
      val flat: NonEmptyVec[Int]                = nested.flatten
      flat.toVector shouldBe Vector(1, 2, 1)
    }

    it("flattens non-empty sets of different element types into their common type, as Vector does") {
      import NonEmptyVecSpec.{ Item, Pen, Sheet }
      val pens: NonEmptySet[Pen]           = NonEmptySet(Pen("blue"))
      val sheets: NonEmptySet[Sheet]       = NonEmptySet(Sheet(4))
      val rows                             = NonEmptyVec(pens, sheets)
      val all: NonEmptyVec[Item]           = rows.flatten
      val explicitItems                    = rows.flatten[Item]
      val explicitTyped: NonEmptyVec[Item] = explicitItems
      val inferred                         = rows.flatten
      val inferredTyped: NonEmptyVec[Item] = inferred
      val expected: Vector[Item]           = Vector(pens.toSet, sheets.toSet).flatten
      all.toVector shouldBe expected
      explicitTyped.toVector shouldBe expected
      inferredTyped.toVector shouldBe expected
    }

    it("transposes into non-empty columns: of a non-empty vector from non-empty rows, of a Vector from others") {
      val rows: NonEmptyVec[NonEmptyVec[Int]]    = NonEmptyVec(NonEmptyVec(1, 2), NonEmptyVec(3, 4))
      val columns: NonEmptyVec[NonEmptyVec[Int]] = rows.transpose
      columns.map(_.toVector).toVector shouldBe Vector(Vector(1, 3), Vector(2, 4))
      val fromLists: Vector[NonEmptyVec[Int]] = NonEmptyVec(List(1, 2), List(3, 4)).transpose
      fromLists.map(_.toVector) shouldBe Vector(Vector(1, 3), Vector(2, 4))
      val zeroWidth: Vector[NonEmptyVec[Int]] = NonEmptyVec(List.empty[Int]).transpose
      zeroWidth shouldBe empty
    }

    it("flattens and transposes rows of either non-empty kind, or both, as Vector does with any rows") {
      val ofSets                                     = NonEmptyVec(NonEmptySet(1, 2), NonEmptySet(3, 4)).transpose
      val ofSetsTyped: NonEmptyVec[NonEmptyVec[Int]] = ofSets
      ofSetsTyped.map(_.toVector).toVector shouldBe Vector(Set(1, 2), Set(3, 4)).transpose
      val bothKinds                                          = NonEmptyVec(NonEmptyVec(1, 2), NonEmptySet(3, 4))
      val bothTransposed                                     = bothKinds.transpose
      val bothTransposedTyped: NonEmptyVec[NonEmptyVec[Int]] = bothTransposed
      bothTransposedTyped.map(_.toVector).toVector shouldBe Vector[Iterable[Int]](Vector(1, 2), Set(3, 4)).transpose
      val bothFlattened                        = bothKinds.flatten
      val bothFlattenedTyped: NonEmptyVec[Int] = bothFlattened
      bothFlattenedTyped.toVector shouldBe Vector(1, 2, 3, 4)
    }

    it("transposes to a given or wider element type, and rows of different element types, as Vector does") {
      // Strict equality has no CanEqual for AnyVal: the results are compared here only.
      given CanEqual[AnyVal, AnyVal] = CanEqual.derived
      import NonEmptyVecSpec.{ Item, Pen, Sheet }
      val rows: NonEmptyVec[NonEmptyVec[Int]]                   = NonEmptyVec(NonEmptyVec(1, 2))
      val explicitInts                                          = rows.transpose[Int]
      val explicitIntsTyped: NonEmptyVec[NonEmptyVec[Int]]      = explicitInts
      val explicitValues                                        = rows.transpose[AnyVal]
      val explicitValuesTyped: NonEmptyVec[NonEmptyVec[AnyVal]] = explicitValues
      val expectedValues: NonEmptyVec[NonEmptyVec[AnyVal]]      = rows.transpose
      explicitIntsTyped.map(_.toVector).toVector shouldBe Vector(Vector(1), Vector(2))
      explicitValuesTyped.map(_.toVector).toVector shouldBe Vector(Vector[AnyVal](1), Vector[AnyVal](2))
      expectedValues.map(_.toVector).toVector shouldBe Vector(Vector[AnyVal](1), Vector[AnyVal](2))
      val pens: NonEmptySet[Pen]                     = NonEmptySet(Pen("blue"))
      val sheets: NonEmptySet[Sheet]                 = NonEmptySet(Sheet(4))
      val items                                      = NonEmptyVec(pens, sheets).transpose
      val itemsTyped: NonEmptyVec[NonEmptyVec[Item]] = items
      itemsTyped.map(_.toVector).toVector shouldBe Vector(Vector[Item](Pen("blue"), Sheet(4)))
    }

    it("shares structure with a non-empty vector it is joined with, as Vector does with a Vector") {
      val threads = java.lang.management.ManagementFactory.getThreadMXBean match {
        case counting: com.sun.management.ThreadMXBean
            if counting.isThreadAllocatedMemorySupported && counting.isThreadAllocatedMemoryEnabled =>
          counting
        case _ => cancel("this JVM does not count the bytes each thread allocates")
      }
      def allocatedBy(work: => Unit): Long = {
        val before = threads.getCurrentThreadAllocatedBytes
        work
        threads.getCurrentThreadAllocatedBytes - before
      }
      val large = NonEmptyVec.unsafeFrom(Vector.range(0, 131072))
      val small = NonEmptyVec(-1)
      (1 to 20).foreach(_ => (small ++ large, large ++: small))
      // A copy of the large vector takes about 600 KB; sharing its nodes, under 1 KB.
      allocatedBy { val _ = small ++ large } should be < 65536L
      allocatedBy { val _ = large ++: small } should be < 65536L
      (small ++ large).toVector shouldBe -1 +: Vector.range(0, 131072)
      (large ++: small).toVector shouldBe Vector.range(0, 131072) :+ -1
      // A function typed to any IterableOnce that returns a non-empty vector: flatMap's builder takes its nodes too.
      val rows: Int => IterableOnce[Int] = number => if (number > 0) large else Nil
      (1 to 20).foreach(_ => small.flatMap(rows) ++ NonEmptyVec(1).flatMap(rows))
      allocatedBy { val _ = NonEmptyVec(1).flatMap(rows) } should be < 65536L
      NonEmptyVec(1).flatMap(rows) shouldBe Vector.range(0, 131072)
    }

    it("parses a non-empty vector, checked or not, by reusing the vector it wraps") {
      val plain   = Vector.range(0, 1000)
      val wrapped = NonEmptyVec.unsafeFrom(plain)
      NonEmptyVec.parse(wrapped).exists(_.toVector eq plain) shouldBe true
      (NonEmptyVec.unsafeFrom(wrapped).toVector eq plain) shouldBe true
    }

    it("takes named arguments in Vector's spelling, reaching its own members, not a deprecated extension") {
      val mapped                        = numbers.map(f = _ + 1)
      val mappedTyped: NonEmptyVec[Int] = mapped
      mappedTyped.toVector shouldBe vector.map(f = _ + 1)
      mappedTyped.toVector shouldBe mappedTyped.toVector
      numbers.filter(pred = _ > 1) shouldBe vector.filter(pred = _ > 1)
      numbers.foldLeft(z = 0)(op = _ + _) shouldBe vector.foldLeft(z = 0)(op = _ + _)
      numbers.indexOf(elem = 2) shouldBe vector.indexOf(elem = 2)
      numbers.max(using ord = Ordering.Int.reverse) shouldBe vector.max(using ord = Ordering.Int.reverse)
    }

    it("goes where the standard library takes an IterableOnce, and is taken where this type takes one") {
      val others: NonEmptyVec[Int] = NonEmptyVec(7, 8)
      Vector(1).flatMap(_ => others) shouldBe Vector(7, 8)
      List(others, others).flatten shouldBe List(7, 8, 7, 8)
      (Vector(0) ++ others) shouldBe Vector(0, 7, 8)
      Vector.from(others) shouldBe Vector(7, 8)
      (for { number <- Vector(1, 2); other <- others } yield number * other) shouldBe Vector(7, 8, 14, 16)
      val joined                        = numbers ++ others
      val joinedTyped: NonEmptyVec[Int] = joined
      joinedTyped.toVector shouldBe vector ++ Vector(7, 8)
      numbers.sameElements(NonEmptyVec(3, 1, 2, 3)) shouldBe true
      numbers.startsWith(NonEmptyVec(3, 1)) shouldBe true
    }

    it("takes an immutable array wherever it takes an array, alone or on some branches, as Vector does") {
      val frozen                          = IArray(7, 8)
      val flag                            = numbers.head > 0
      val flatMapped                      = numbers.flatMap(_ => frozen)
      val flatMappedTyped: Vector[Int]    = flatMapped
      val guarded                         = for { number <- numbers if number > 2; copy <- frozen } yield copy
      val guardedTyped: Vector[Int]       = guarded
      val zipped                          = numbers.zip(if (flag) frozen else List(2))
      val zippedTyped: Vector[(Int, Int)] = zipped
      val patched                         = numbers.patch(0, if (flag) frozen else List(2), 1)
      val patchedTyped: Vector[Int]       = patched
      flatMappedTyped shouldBe vector.flatMap(_ => frozen)
      guardedTyped shouldBe (for { number <- vector if number > 2; copy <- frozen } yield copy)
      zippedTyped shouldBe vector.zip(if (flag) frozen else List(2))
      patchedTyped shouldBe vector.patch(0, if (flag) frozen else List(2), 1)
    }

    it("zips with an array or a string on some branches into a Vector, as Vector does") {
      val flag                                  = numbers.head > 0
      val withArray                             = numbers.zip(if (flag) Array(7) else List(8))
      val withArrayTyped: Vector[(Int, Int)]    = withArray
      val withString                            = NonEmptyVec('x').zip(if (flag) "az" else List('b'))
      val withStringTyped: Vector[(Char, Char)] = withString
      withArrayTyped shouldBe vector.zip(if (flag) Array(7) else List(8))
      withStringTyped shouldBe Vector(('x', 'a'))
    }

    it("zips with a non-empty collection into a non-empty vector, with others into a Vector") {
      val withVector: NonEmptyVec[(Int, String)] = numbers.zip(NonEmptyVec("a", "b"))
      withVector.toVector shouldBe Vector((3, "a"), (1, "b"))
      val withSet: NonEmptyVec[(Int, String)] = numbers.zip(NonEmptySet("a"))
      withSet.toVector shouldBe Vector((3, "a"))
      val withList: Vector[(Int, String)] = numbers.zip(List.empty[String])
      withList shouldBe empty
      val withAll: NonEmptyVec[(Int, String)] = numbers.zipAll(List("a"), 0, "-")
      withAll.toVector shouldBe vector.zipAll(List("a"), 0, "-")
    }

    it("unzips into non-empty vectors") {
      val (numbersPart, lettersPart)           = NonEmptyVec((1, "a"), (2, "b")).unzip
      val unzippedNumbers: NonEmptyVec[Int]    = numbersPart
      val unzippedLetters: NonEmptyVec[String] = lettersPart
      unzippedNumbers.toVector shouldBe Vector(1, 2)
      unzippedLetters.toVector shouldBe Vector("a", "b")
      val (first, second, third)       = NonEmptyVec((1, "a", true)).unzip3
      val firsts: NonEmptyVec[Int]     = first
      val seconds: NonEmptyVec[String] = second
      val thirds: NonEmptyVec[Boolean] = third
      (firsts.head, seconds.head, thirds.head) shouldBe (1, "a", true)
    }

    it("collects into a Vector") {
      val collected: Vector[Int] = numbers.collect { case number if number > 2 => number }
      collected shouldBe Vector(3, 3)
    }
  }

  describe("grouping") {
    it("keeps every group, window and permutation non-empty") {
      val byParity: Map[Int, NonEmptyVec[Int]] = numbers.groupBy(_ % 2)
      byParity.view.mapValues(_.toVector).toMap shouldBe vector.groupBy(_ % 2)
      val mapped: Map[Int, NonEmptyVec[String]] = numbers.groupMap(_ % 2)(_.toString)
      mapped.view.mapValues(_.toVector).toMap shouldBe vector.groupMap(_ % 2)(_.toString)
      numbers.groupMapReduce(_ % 2)(identity)(_ + _) shouldBe vector.groupMapReduce(_ % 2)(identity)(_ + _)
      val grouped: Iterator[NonEmptyVec[Int]] = numbers.grouped(3)
      grouped.map(_.toVector).toVector shouldBe vector.grouped(3).toVector
      val sliding: Iterator[NonEmptyVec[Int]] = numbers.sliding(2)
      sliding.map(_.toVector).toVector shouldBe vector.sliding(2).toVector
      val stepped: Iterator[NonEmptyVec[Int]] = numbers.sliding(2, 3)
      stepped.map(_.toVector).toVector shouldBe vector.sliding(2, 3).toVector
      val permutations: Iterator[NonEmptyVec[Int]] = numbers.permutations
      permutations.map(_.toVector).toVector shouldBe vector.permutations.toVector
    }

    it("yields plain Vectors where Vector yields an empty one") {
      val combinations: Iterator[Vector[Int]] = numbers.combinations(0)
      combinations.toVector shouldBe Vector(Vector.empty)
      numbers.combinations(2).toVector shouldBe vector.combinations(2).toVector
      val tails: Iterator[Vector[Int]] = numbers.tails
      tails.toVector shouldBe vector.tails.toVector
      val inits: Iterator[Vector[Int]] = numbers.inits
      inits.toVector shouldBe vector.inits.toVector
    }
  }

  describe("selecting") {
    it("returns a plain Vector, which may be empty") {
      val nothing: Vector[Int] = numbers.filter(_ > 9)
      nothing shouldBe empty
      numbers.filterNot(_ == 3) shouldBe vector.filterNot(_ == 3)
      val guarded: Vector[Int] = for (number <- numbers if number > 1) yield number
      guarded shouldBe Vector(3, 2, 3)
      numbers.partition(_ > 2) shouldBe vector.partition(_ > 2)
      numbers.partitionMap(number => if (number > 2) Left(number) else Right(number.toString)) shouldBe
        vector.partitionMap(number => if (number > 2) Left(number) else Right(number.toString))
      numbers.span(_ > 2) shouldBe vector.span(_ > 2)
      numbers.splitAt(1) shouldBe vector.splitAt(1)
      numbers.take(2) shouldBe vector.take(2)
      numbers.takeRight(2) shouldBe vector.takeRight(2)
      numbers.takeWhile(_ > 2) shouldBe vector.takeWhile(_ > 2)
      numbers.drop(4) shouldBe empty
      numbers.dropRight(1) shouldBe vector.dropRight(1)
      numbers.dropWhile(_ > 2) shouldBe vector.dropWhile(_ > 2)
      numbers.slice(1, 3) shouldBe vector.slice(1, 3)
      NonEmptyVec(1).tail shouldBe empty
      NonEmptyVec(1).init shouldBe empty
      numbers.diff(List(3)) shouldBe vector.diff(List(3))
      numbers.intersect(List(3, 2)) shouldBe vector.intersect(List(3, 2))
    }
  }

  describe("for comprehensions with a guard") {
    it("filters, then generates from any collection, non-empty or not, into a plain Vector") {
      val sums: Vector[Int] = for {
        number <- numbers if number > 2
        offset <- NonEmptyVec(10, 20)
      } yield number + offset
      sums shouldBe Vector(13, 23, 13, 23)
      val fromList: Vector[Int] = for {
        number <- numbers if number > 2
        offset <- List(10)
      } yield number + offset
      fromList shouldBe Vector(13, 13)
      val fromSet: Vector[Int] = for {
        number <- numbers if number > 2
        offset <- NonEmptySet(10, 20)
      } yield number + offset
      fromSet shouldBe vector.withFilter(_ > 2).flatMap(number => Set(10, 20).map(number + _))
      val twoGuards: Vector[Int] =
        for (
          number <- numbers if number > 1
          if number < 3
        ) yield number
      twoGuards shouldBe Vector(2)
      val seen = mutable.ArrayBuffer.empty[Int]
      for (number <- numbers if number < 3) seen += number
      seen.toVector shouldBe Vector(1, 2)
    }

    it("is a standard WithFilter over Vector, and serializes as the standard one does") {
      val positives: scala.collection.WithFilter[Int, Vector] = numbers.withFilter(_ > 1)
      positives.map(identity) shouldBe Vector(3, 2, 3)
      SerializationRoundTrip(numbers.withFilter(_ > 1).withFilter(_ < 3)).map(identity) shouldBe Vector(2)
      SerializationRoundTrip(vector.withFilter(_ > 1)).map(identity) shouldBe Vector(3, 2, 3)
    }

    it("generates from arrays and strings after a guard, as Vector does") {
      val fromArray: Vector[Int] = for {
        number <- numbers if number > 2
        copy   <- Array(number, number)
      } yield copy
      fromArray shouldBe Vector(3, 3, 3, 3)
      val fromString: Vector[Char] = for {
        word   <- NonEmptyVec("ab", "c") if word.length > 1
        letter <- word
      } yield letter
      fromString shouldBe Vector('a', 'b')
      val inferred = for {
        number <- numbers if number > 2
        copy   <- Array(number)
      } yield copy
      val inferredTyped: Vector[Int] = inferred
      inferredTyped shouldBe Vector(3, 3)
    }

    it("generates from strings at a wider element type, and from arrays on some branches, after a guard") {
      // Strict equality has no CanEqual for AnyVal: the results are compared here only.
      given CanEqual[AnyVal, AnyVal] = CanEqual.derived
      val widenedChars: Vector[AnyVal] = for {
        word   <- NonEmptyVec("ab", "c") if word.length > 1
        letter <- word
      } yield letter
      widenedChars shouldBe Vector[AnyVal]('a', 'b')
      val explicitChars: Vector[Char] = NonEmptyVec("ab", "c").withFilter(_.length > 1).flatMap[Char](word => word)
      explicitChars shouldBe Vector('a', 'b')
      val ints: Array[Int]                  = Array(7)
      val widenedArray                      = numbers.withFilter(_ > 2).flatMap[AnyVal](_ => ints)
      val widenedArrayTyped: Vector[AnyVal] = widenedArray
      widenedArrayTyped shouldBe Vector[AnyVal](7, 7)

      val mixed = numbers.withFilter(_ > 1).flatMap(number => if (number > 2) Array(number) else List(-number))

      val mixedTyped: Vector[Int] = mixed
      mixedTyped shouldBe Vector(3, -2, 3)
    }
  }

  describe("folding and reducing") {
    it("answers without an Option") {
      numbers.fold(0)(_ + _) shouldBe 9
      numbers.foldLeft("")(_ + _) shouldBe "3123"
      numbers.foldRight("")(_.toString + _) shouldBe "3123"
      numbers.reduce(_ + _) shouldBe 9
      numbers.reduceLeft(_ - _) shouldBe vector.reduceLeft(_ - _)
      numbers.reduceRight(_ - _) shouldBe vector.reduceRight(_ - _)
      numbers.max shouldBe 3
      numbers.min shouldBe 1
      numbers.maxBy(number => -number) shouldBe 1
      numbers.minBy(number => -number) shouldBe 3
      numbers.sum shouldBe 9
      numbers.product shouldBe 18
    }
  }

  describe("explicit context arguments") {
    it("are passed with using, as the standard collections take them under Scala 3") {
      val descending                 = Ordering.Int.reverse
      val sorted: NonEmptyVec[Int]   = numbers.sorted(using descending)
      val sortedBy: NonEmptyVec[Int] = numbers.sortBy(number => number % 2)(using descending)
      sorted.toVector shouldBe vector.sorted(using descending)
      sortedBy.toVector shouldBe vector.sortBy(number => number % 2)(using descending)
      numbers.max(using descending) shouldBe vector.max(using descending)
      numbers.min(using descending) shouldBe vector.min(using descending)
      numbers.maxBy(number => number % 3)(using descending) shouldBe vector.maxBy(number => number % 3)(
        using descending
      )
      numbers.minBy(number => number % 3)(using descending) shouldBe vector.minBy(number => number % 3)(
        using descending
      )
      numbers.sum(using Numeric.IntIsIntegral) shouldBe vector.sum(using Numeric.IntIsIntegral)
    }
  }

  describe("querying") {
    it("answers as Vector does") {
      numbers.count(_ == 3) shouldBe 2
      numbers.exists(_ == 2) shouldBe true
      numbers.forall(_ > 0) shouldBe true
      numbers.find(_ < 3) shouldBe Some(1)
      numbers.findLast(_ > 1) shouldBe Some(3)
      numbers.collectFirst { case number if number < 3 => number * 10 } shouldBe Some(10)
      val seen = mutable.ArrayBuffer.empty[Int]
      numbers.foreach(number => seen += number)
      seen.toVector shouldBe vector
      numbers.contains(2) shouldBe true
      numbers.containsSlice(List(1, 2)) shouldBe true
      numbers.sameElements(List(3, 1, 2, 3)) shouldBe true
      numbers.startsWith(List(3, 1)) shouldBe true
      numbers.startsWith(List(1, 2), 1) shouldBe true
      numbers.endsWith(List(2, 3)) shouldBe true
      numbers.corresponds(Iterator(4, 2, 3, 4))(_ < _) shouldBe true
      numbers.corresponds(List(4, 2, 3, 4))(_ < _) shouldBe true
    }

    it("finds indices as Vector does") {
      numbers.indexOf(3) shouldBe 0
      numbers.indexOf(3, 1) shouldBe 3
      numbers.indexOfSlice(List(2, 3)) shouldBe 2
      numbers.indexOfSlice(List(3), 1) shouldBe 3
      numbers.indexWhere(_ < 3) shouldBe 1
      numbers.indexWhere(_ > 2, 1) shouldBe 3
      numbers.lastIndexOf(3) shouldBe 3
      numbers.lastIndexOf(3, 2) shouldBe 0
      numbers.lastIndexOfSlice(List(3)) shouldBe 3
      numbers.lastIndexOfSlice(List(3), 2) shouldBe 0
      numbers.lastIndexWhere(_ < 3) shouldBe 2
      numbers.lastIndexWhere(_ > 2, 2) shouldBe 0
      numbers.segmentLength(_ > 2) shouldBe 1
      numbers.segmentLength(_ < 3, 1) shouldBe 2
      NonEmptyVec(1, 2, 3).search(2) shouldBe a[Found]
      NonEmptyVec(1, 2, 3).search(2).insertionPoint shouldBe 1
      NonEmptyVec(1, 2, 3).search(3, 0, 2).insertionPoint shouldBe Vector(1, 2, 3).search(3, 0, 2).insertionPoint
    }
  }

  describe("rendering and copying") {
    it("renders and copies as Vector does") {
      numbers.mkString shouldBe "3123"
      numbers.mkString(",") shouldBe "3,1,2,3"
      numbers.mkString("[", ",", "]") shouldBe "[3,1,2,3]"
      val builder = new mutable.StringBuilder
      (numbers.addString(builder) eq builder) shouldBe true
      builder.toString shouldBe "3123"
      numbers.addString(new mutable.StringBuilder, "-").toString shouldBe "3-1-2-3"
      numbers.addString(new mutable.StringBuilder, "<", "-", ">").toString shouldBe "<3-1-2-3>"
      val destination = Array.fill(6)(0)
      numbers.copyToArray(destination) shouldBe 4
      numbers.copyToArray(destination, 4) shouldBe 2
      numbers.copyToArray(destination, 0, 1) shouldBe 1
      destination.toVector shouldBe Vector(3, 1, 2, 3, 3, 1)
    }
  }

  describe("as a partial function from index to element") {
    it("composes as Vector does") {
      numbers.andThen((number: Int) => number * 2)(0) shouldBe 6
      val onlyThree: PartialFunction[Int, String] = { case 3 => "three" }
      numbers.andThen(onlyThree).isDefinedAt(1) shouldBe false
      numbers.compose((text: String) => text.length)("ab") shouldBe 2
      val first: PartialFunction[String, Int] = { case "first" => 0 }
      numbers.compose(first)("first") shouldBe 3
      val fallback: PartialFunction[Int, Int] = { case _ => -1 }
      numbers.orElse(fallback)(9) shouldBe -1
      numbers.applyOrElse(9, (_: Int) => -1) shouldBe -1
      val seen = mutable.ArrayBuffer.empty[Int]
      numbers.runWith(number => seen += number)(1) shouldBe true
      seen.toVector shouldBe Vector(1)
      numbers.elementWise.unapplySeq(Seq(0, 2)) shouldBe Some(Seq(3, 2))
      numbers.unapply(2) shouldBe Some(2)
      numbers.unapply(9) shouldBe None
    }
  }
}

object NonEmptyVecSpec {

  /** Element types for sets of different types under one supertype. */
  private sealed trait Item derives CanEqual

  private final case class Pen(color: String) extends Item

  private final case class Sheet(size: Int) extends Item
}
