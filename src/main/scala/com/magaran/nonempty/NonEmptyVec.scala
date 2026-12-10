package com.magaran.nonempty

import scala.annotation.targetName
import scala.collection.mutable
import scala.collection.Factory
import scala.collection.IndexedSeqView
import scala.collection.IterableOps.SizeCompareOps
import scala.collection.LazyZip2
import scala.collection.Searching.SearchResult
import scala.collection.Stepper
import scala.collection.StepperShape
import scala.reflect.ClassTag

/** A `Vector` that holds at least one element.
  *
  * An opaque type over `Vector` with no upper bound: it is not a `Vector`, a `Seq` or an `Iterable`, so a method that
  * takes one of those receives `.toVector`. There is no implicit conversion.
  *
  * Every public `Vector` method is offered as an extension method of the same name, with the most precise result type
  * the non-emptiness allows. One that provably keeps an element returns a `NonEmptyVec` (`map`, `distinct`, `sortBy`,
  * `appended`, ...); one that can remove every element returns a plain `Vector` (`filter`, `tail`, `drop`, ...).
  * Methods that only make sense on a collection that may be empty are not offered: `isEmpty`, `nonEmpty`,
  * `headOption`, `lastOption`, `maxOption`, `minOption`, `maxByOption`, `minByOption`, `reduceOption`,
  * `reduceLeftOption`, `reduceRightOption`. Deprecated `Vector` methods are not offered either.
  */
opaque type NonEmptyVec[+A] = Vector[A]

object NonEmptyVec {

  /** The vector of `element` followed by `elements`. */
  def apply[A](element: A, elements: A*): NonEmptyVec[A] =
    Vector.newBuilder[A].addOne(element).addAll(elements).result()

  /** `elements` as a non-empty vector, or `None` when there are none. A `Vector` is reused, not copied. */
  def parse[A](elements: IterableOnce[A]): Option[NonEmptyVec[A]] = {
    val vector = Vector.from(elements)
    if (vector.isEmpty) None else Some(vector)
  }

  /** `elements` as a non-empty vector, for a caller that has already established there is at least one. A `Vector` is
    * reused, not copied.
    *
    * @throws IllegalArgumentException
    *   when there are no elements
    */
  def unsafeFrom[A](elements: IterableOnce[A]): NonEmptyVec[A] = {
    val vector = Vector.from(elements)
    if (vector.isEmpty) throw new IllegalArgumentException("NonEmptyVec.unsafeFrom: no elements, at least one required")
    else vector
  }

  /** `vector` as a non-empty vector, unchecked: for this library's own code, where non-emptiness is already proven. */
  private[nonempty] def assumeNonEmpty[A](vector: Vector[A]): NonEmptyVec[A] = vector

  given nonEmptyVecCanEqual[A, B](using CanEqual[A, B]): CanEqual[NonEmptyVec[A], NonEmptyVec[B]] = CanEqual.derived

  /** What a guard in a `for` comprehension yields: the standard `WithFilter`'s four operations, with `flatMap` also
    * taking a function to a non-empty vector, as `NonEmptyVec#flatMap` does, so a non-empty generator can follow the
    * guard. A guard can drop every element, so every result is a plain `Vector`.
    */
  final class WithFilter[+A] private[NonEmptyVec] (vector: Vector[A], predicate: A => Boolean) {

    def map[B](function: A => B): Vector[B] = vector.withFilter(predicate).map(function)

    def flatMap[B](function: A => NonEmptyVec[B]): Vector[B] = vector.withFilter(predicate).flatMap(function)

    @targetName("flatMapIterableOnce")
    def flatMap[B](function: A => IterableOnce[B]): Vector[B] = vector.withFilter(predicate).flatMap(function)

    def foreach[U](function: A => U): Unit = vector.withFilter(predicate).foreach(function)

    def withFilter(other: A => Boolean): WithFilter[A] =
      new WithFilter(vector, element => predicate(element) && other(element))
  }

  /** Every extension method, kept in an object of their own so that none overloads the constructor `apply`:
    * `NonEmptyVec(inner)(1)` builds the outer vector and then indexes it, as `Vector(inner)(1)` does.
    */
  given nonEmptyVecOperations: Operations.type = Operations

  object Operations {

    // Right-associative operators: the left operand is the element(s), the right one the vector.
    extension [B](element: B) {

      /** `element` followed by the vector. */
      def +: [A <: B](vector: NonEmptyVec[A]): NonEmptyVec[B] = element +: vector
    }

    extension [B](prefix: IterableOnce[B]) {

      /** `prefix`'s elements followed by the vector's. */
      def ++: [A <: B](vector: NonEmptyVec[A]): NonEmptyVec[B] = prefix ++: vector
    }

    // A vector of non-empty vectors keeps both levels non-empty.
    extension [B](nested: NonEmptyVec[NonEmptyVec[B]]) {

      /** Every inner vector's elements, in order: never empty, since each inner vector has one. */
      def flatten: NonEmptyVec[B] = nested.flatten

      /** Rows to columns. Every row must have the same length, as `Vector#transpose` requires. */
      def transpose: NonEmptyVec[NonEmptyVec[B]] = nested.transpose
    }

    extension [A](vector: NonEmptyVec[A]) {

      // Leaving the type

      /** The elements as a plain `Vector`: the same instance, no copy. */
      def toVector: Vector[A] = vector

      /** The elements as a non-empty `List`, read from one iterator, with no intermediate `tail` vector. */
      def toList: ::[A] = {
        val elements = vector.iterator
        ::(elements.next(), elements.toList)
      }

      /** The distinct elements as a non-empty set. */
      def toSet[B >: A]: NonEmptySet[B] = NonEmptySet.assumeNonEmpty(vector.toSet[B])

      def toSeq: Vector[A]                                   = vector
      def toIndexedSeq: IndexedSeq[A]                        = vector
      def toArray[B >: A: ClassTag]: Array[B]                = vector.toArray[B]
      def toBuffer[B >: A]: mutable.Buffer[B]                = vector.toBuffer[B]
      def toMap[K, V](using asPair: A <:< (K, V)): Map[K, V] = vector.toMap
      def to[C](factory: Factory[A, C]): C                   = vector.to(factory)
      def iterator: Iterator[A]                              = vector.iterator
      def reverseIterator: Iterator[A]                       = vector.reverseIterator
      def view: IndexedSeqView[A]                            = vector.view

      // `Vector#lazyZip` types its source as the receiver's singleton, here a NonEmptyVec, which has no `BuildFrom`:
      // `lazyZip(...).map(...)` would not compile. The source is this very Vector, so widening it to one holds.
      def lazyZip[B](that: Iterable[B]): LazyZip2[A, B, Vector[A]] =
        vector.lazyZip(that).asInstanceOf[LazyZip2[A, B, Vector[A]]]

      def stepper[S <: Stepper[?]](using shape: StepperShape[A, S]): S & Stepper.EfficientSplit = vector.stepper

      // Element access and size

      def apply(index: Int): A                  = vector(index)
      def head: A                               = vector.head
      def last: A                               = vector.last
      def length: Int                           = vector.length
      def size: Int                             = vector.size
      def knownSize: Int                        = vector.knownSize
      def lengthCompare(length: Int): Int       = vector.lengthCompare(length)
      def lengthCompare(that: Iterable[?]): Int = vector.lengthCompare(that)
      def lengthIs: SizeCompareOps              = vector.lengthIs
      def sizeCompare(otherSize: Int): Int      = vector.sizeCompare(otherSize)
      def sizeCompare(that: Iterable[?]): Int   = vector.sizeCompare(that)
      def sizeIs: SizeCompareOps                = vector.sizeIs
      def indices: Range                        = vector.indices
      def isDefinedAt(index: Int): Boolean      = vector.isDefinedAt(index)
      def lift: Int => Option[A]                = vector.lift

      // Growing and updating: the vector keeps at least the elements it had

      def appended[B >: A](element: B): NonEmptyVec[B]                  = vector.appended(element)
      def :+ [B >: A](element: B): NonEmptyVec[B]                       = vector :+ element
      def prepended[B >: A](element: B): NonEmptyVec[B]                 = vector.prepended(element)
      def appendedAll[B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]  = vector.appendedAll(suffix)
      def :++ [B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]         = vector :++ suffix
      def ++ [B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]          = vector ++ suffix
      def concat[B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]       = vector.concat(suffix)
      def prependedAll[B >: A](prefix: IterableOnce[B]): NonEmptyVec[B] = vector.prependedAll(prefix)
      def padTo[B >: A](length: Int, element: B): NonEmptyVec[B]        = vector.padTo(length, element)
      def updated[B >: A](index: Int, element: B): NonEmptyVec[B]       = vector.updated(index, element)

      /** Can replace every element with nothing, so the result may be empty. */
      def patch[B >: A](from: Int, other: IterableOnce[B], replaced: Int): Vector[B] =
        vector.patch(from, other, replaced)

      // Transforming: one result per element, or a reordering, keeps the vector non-empty

      def map[B](function: A => B): NonEmptyVec[B] = vector.map(function)

      /** Each element to a non-empty vector, concatenated: never empty. */
      def flatMap[B](function: A => NonEmptyVec[B]): NonEmptyVec[B] = vector.flatMap(function)

      /** Each element to a collection that may be empty, concatenated: may be empty. */
      @targetName("flatMapIterableOnce")
      def flatMap[B](function: A => IterableOnce[B]): Vector[B] = vector.flatMap(function)

      def flatten[B](using toIterableOnce: A => IterableOnce[B]): Vector[B] = vector.flatten

      /** Rows to columns. Zero-width rows give no column, so the outer Vector may be empty; every column holds one element
        * per row, and there is a row, so each column is non-empty.
        */
      def transpose[B](using asIterable: A => Iterable[B]): Vector[NonEmptyVec[B]] = vector.transpose

      def collect[B](partialFunction: PartialFunction[A, B]): Vector[B]            = vector.collect(partialFunction)
      def distinct: NonEmptyVec[A]                                                 = vector.distinct
      def distinctBy[B](function: A => B): NonEmptyVec[A]                          = vector.distinctBy(function)
      def reverse: NonEmptyVec[A]                                                  = vector.reverse
      def sorted[B >: A](using ordering: Ordering[B]): NonEmptyVec[A]              = vector.sorted[B]
      def sortBy[B](function: A => B)(using ordering: Ordering[B]): NonEmptyVec[A] = vector.sortBy(function)
      def sortWith(lessThan: (A, A) => Boolean): NonEmptyVec[A]                    = vector.sortWith(lessThan)
      def tapEach[U](function: A => U): NonEmptyVec[A]                             = vector.tapEach(function)
      def zipWithIndex: NonEmptyVec[(A, Int)]                                      = vector.zipWithIndex

      /** Pairs up to the shorter side, which has an element too: never empty. */
      def zip[B](that: NonEmptyVec[B]): NonEmptyVec[(A, B)] = vector.zip(that)

      /** Pairs up to the shorter side, which has an element too: never empty. */
      def zip[B](that: NonEmptySet[B]): NonEmptyVec[(A, B)] = vector.zip(that.toSet)

      /** Pairs up to the shorter side, which may be empty. */
      def zip[B](that: IterableOnce[B]): Vector[(A, B)] = vector.zip(that)

      def zipAll[A1 >: A, B](that: Iterable[B], thisElement: A1, thatElement: B): NonEmptyVec[(A1, B)] =
        vector.zipAll(that, thisElement, thatElement)

      def unzip[A1, A2](using asPair: A => (A1, A2)): (NonEmptyVec[A1], NonEmptyVec[A2]) = vector.unzip

      def unzip3[A1, A2, A3](using asTriple: A => (A1, A2, A3)): (NonEmptyVec[A1], NonEmptyVec[A2], NonEmptyVec[A3]) =
        vector.unzip3

      def scan[B >: A](initial: B)(operation: (B, B) => B): NonEmptyVec[B] = vector.scan(initial)(operation)
      def scanLeft[B](initial: B)(operation: (B, A) => B): NonEmptyVec[B]  = vector.scanLeft(initial)(operation)
      def scanRight[B](initial: B)(operation: (A, B) => B): NonEmptyVec[B] = vector.scanRight(initial)(operation)

      // Grouping: every group, window and permutation holds an element

      def groupBy[K](key: A => K): Map[K, NonEmptyVec[A]] = vector.groupBy(key)

      def groupMap[K, B](key: A => K)(function: A => B): Map[K, NonEmptyVec[B]] = vector.groupMap(key)(function)

      def groupMapReduce[K, B](key: A => K)(function: A => B)(reduce: (B, B) => B): Map[K, B] =
        vector.groupMapReduce(key)(function)(reduce)

      def grouped(size: Int): Iterator[NonEmptyVec[A]]            = vector.grouped(size)
      def sliding(size: Int): Iterator[NonEmptyVec[A]]            = vector.sliding(size)
      def sliding(size: Int, step: Int): Iterator[NonEmptyVec[A]] = vector.sliding(size, step)
      def permutations: Iterator[NonEmptyVec[A]]                  = vector.permutations

      /** `combinations(0)` yields one empty combination. */
      def combinations(size: Int): Iterator[Vector[A]] = vector.combinations(size)

      /** The last tail is empty. */
      def tails: Iterator[Vector[A]] = vector.tails

      /** The last init is empty. */
      def inits: Iterator[Vector[A]] = vector.inits

      // Selecting: may keep nothing, so a plain Vector

      def filter(predicate: A => Boolean): Vector[A]                                    = vector.filter(predicate)
      def filterNot(predicate: A => Boolean): Vector[A]                                 = vector.filterNot(predicate)
      def withFilter(predicate: A => Boolean): WithFilter[A]                            = new WithFilter(vector, predicate)
      def partition(predicate: A => Boolean): (Vector[A], Vector[A])                    = vector.partition(predicate)
      def partitionMap[A1, A2](function: A => Either[A1, A2]): (Vector[A1], Vector[A2]) = vector.partitionMap(function)
      def span(predicate: A => Boolean): (Vector[A], Vector[A])                         = vector.span(predicate)
      def splitAt(index: Int): (Vector[A], Vector[A])                                   = vector.splitAt(index)
      def take(count: Int): Vector[A]                                                   = vector.take(count)
      def takeRight(count: Int): Vector[A]                                              = vector.takeRight(count)
      def takeWhile(predicate: A => Boolean): Vector[A]                                 = vector.takeWhile(predicate)
      def drop(count: Int): Vector[A]                                                   = vector.drop(count)
      def dropRight(count: Int): Vector[A]                                              = vector.dropRight(count)
      def dropWhile(predicate: A => Boolean): Vector[A]                                 = vector.dropWhile(predicate)
      def slice(from: Int, until: Int): Vector[A]                                       = vector.slice(from, until)
      def tail: Vector[A]                                                               = vector.tail
      def init: Vector[A]                                                               = vector.init
      def diff[B >: A](that: scala.collection.Seq[B]): Vector[A]                        = vector.diff(that)
      def intersect[B >: A](that: scala.collection.Seq[B]): Vector[A]                   = vector.intersect(that)

      // Folding and reducing: an element is always there, so no Option

      def fold[A1 >: A](initial: A1)(operation: (A1, A1) => A1): A1  = vector.fold(initial)(operation)
      def foldLeft[B](initial: B)(operation: (B, A) => B): B         = vector.foldLeft(initial)(operation)
      def foldRight[B](initial: B)(operation: (A, B) => B): B        = vector.foldRight(initial)(operation)
      def reduce[B >: A](operation: (B, B) => B): B                  = vector.reduce(operation)
      def reduceLeft[B >: A](operation: (B, A) => B): B              = vector.reduceLeft(operation)
      def reduceRight[B >: A](operation: (A, B) => B): B             = vector.reduceRight(operation)
      def max[B >: A](using ordering: Ordering[B]): A                = vector.max[B]
      def min[B >: A](using ordering: Ordering[B]): A                = vector.min[B]
      def maxBy[B](function: A => B)(using ordering: Ordering[B]): A = vector.maxBy(function)
      def minBy[B](function: A => B)(using ordering: Ordering[B]): A = vector.minBy(function)
      def sum[B >: A](using numeric: Numeric[B]): B                  = vector.sum[B]
      def product[B >: A](using numeric: Numeric[B]): B              = vector.product[B]

      // Querying

      def count(predicate: A => Boolean): Int                                 = vector.count(predicate)
      def exists(predicate: A => Boolean): Boolean                            = vector.exists(predicate)
      def forall(predicate: A => Boolean): Boolean                            = vector.forall(predicate)
      def find(predicate: A => Boolean): Option[A]                            = vector.find(predicate)
      def findLast(predicate: A => Boolean): Option[A]                        = vector.findLast(predicate)
      def collectFirst[B](partialFunction: PartialFunction[A, B]): Option[B]  = vector.collectFirst(partialFunction)
      def foreach[U](function: A => U): Unit                                  = vector.foreach(function)
      def contains[A1 >: A](element: A1): Boolean                             = vector.contains(element)
      def containsSlice[B >: A](that: scala.collection.Seq[B]): Boolean       = vector.containsSlice(that)
      def sameElements[B >: A](that: IterableOnce[B]): Boolean                = vector.sameElements(that)
      def startsWith[B >: A](that: IterableOnce[B], offset: Int = 0): Boolean = vector.startsWith(that, offset)
      def endsWith[B >: A](that: Iterable[B]): Boolean                        = vector.endsWith(that)

      def corresponds[B](that: IterableOnce[B])(predicate: (A, B) => Boolean): Boolean =
        vector.corresponds(that)(predicate)

      def corresponds[B](that: scala.collection.Seq[B])(predicate: (A, B) => Boolean): Boolean =
        vector.corresponds(that)(predicate)

      def indexOf[B >: A](element: B): Int                                       = vector.indexOf(element)
      def indexOf[B >: A](element: B, from: Int): Int                            = vector.indexOf(element, from)
      def indexOfSlice[B >: A](that: scala.collection.Seq[B]): Int               = vector.indexOfSlice(that)
      def indexOfSlice[B >: A](that: scala.collection.Seq[B], from: Int): Int    = vector.indexOfSlice(that, from)
      def indexWhere(predicate: A => Boolean): Int                               = vector.indexWhere(predicate)
      def indexWhere(predicate: A => Boolean, from: Int): Int                    = vector.indexWhere(predicate, from)
      def lastIndexOf[B >: A](element: B, end: Int = vector.length - 1): Int     = vector.lastIndexOf(element, end)
      def lastIndexOfSlice[B >: A](that: scala.collection.Seq[B]): Int           = vector.lastIndexOfSlice(that)
      def lastIndexOfSlice[B >: A](that: scala.collection.Seq[B], end: Int): Int = vector.lastIndexOfSlice(that, end)
      def lastIndexWhere(predicate: A => Boolean): Int                           = vector.lastIndexWhere(predicate)
      def lastIndexWhere(predicate: A => Boolean, end: Int): Int                 = vector.lastIndexWhere(predicate, end)
      def segmentLength(predicate: A => Boolean): Int                            = vector.segmentLength(predicate)
      def segmentLength(predicate: A => Boolean, from: Int): Int                 = vector.segmentLength(predicate, from)

      def search[B >: A](element: B)(using ordering: Ordering[B]): SearchResult = vector.search(element)

      def search[B >: A](element: B, from: Int, to: Int)(using ordering: Ordering[B]): SearchResult =
        vector.search(element, from, to)

      // Rendering and copying

      def mkString: String                                                = vector.mkString
      def mkString(separator: String): String                             = vector.mkString(separator)
      def mkString(start: String, separator: String, end: String): String = vector.mkString(start, separator, end)
      def addString(builder: mutable.StringBuilder): builder.type         = vector.addString(builder)

      def addString(builder: mutable.StringBuilder, separator: String): builder.type =
        vector.addString(builder, separator)

      def addString(builder: mutable.StringBuilder, start: String, separator: String, end: String): builder.type =
        vector.addString(builder, start, separator, end)

      def copyToArray[B >: A](destination: Array[B]): Int             = vector.copyToArray(destination)
      def copyToArray[B >: A](destination: Array[B], start: Int): Int = vector.copyToArray(destination, start)

      def copyToArray[B >: A](destination: Array[B], start: Int, length: Int): Int =
        vector.copyToArray(destination, start, length)

      // The vector as a partial function from index to element

      def andThen[C](function: A => C): PartialFunction[Int, C]             = vector.andThen(function)
      def compose[S](function: S => Int): S => A                            = vector.compose(function)
      def runWith[U](action: A => U): Int => Boolean                        = vector.runWith(action)
      def elementWise: PartialFunction.ElementWiseExtractor[Int, A]         = vector.elementWise
      def applyOrElse[A1 <: Int, B1 >: A](index: A1, default: A1 => B1): B1 = vector.applyOrElse(index, default)

      def andThen[C](partialFunction: PartialFunction[A, C]): PartialFunction[Int, C] =
        vector.andThen(partialFunction)

      def compose[R](partialFunction: PartialFunction[R, Int]): PartialFunction[R, A] =
        vector.compose(partialFunction)

      def orElse[A1 <: Int, B1 >: A](that: PartialFunction[A1, B1]): PartialFunction[A1, B1] = vector.orElse(that)
      def unapply(index: Int): Option[A]                                                     = vector.unapply(index)
    }
  }
}
