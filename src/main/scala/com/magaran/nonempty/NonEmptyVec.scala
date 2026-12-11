package com.magaran.nonempty

import scala.annotation.implicitNotFound
import scala.annotation.targetName
import scala.collection.immutable.ArraySeq
import scala.collection.immutable.WrappedString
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
    * taking a function to a non-empty vector or set, as `NonEmptyVec#flatMap` does, so a non-empty generator can
    * follow the guard. A guard can drop every element, so every result is a plain `Vector`. An array or string
    * generator works as on a `Vector`: overloads of their own, since an overloaded method applies no conversion to the
    * function's result.
    */
  final class WithFilter[+A] private[NonEmptyVec] (vector: Vector[A], predicate: A => Boolean) {

    infix def map[B](function: A => B): Vector[B] = vector.withFilter(predicate).map(function)

    infix def flatMap[B](function: A => NonEmptyVec[B]): Vector[B] = vector.withFilter(predicate).flatMap(function)

    @targetName("flatMapNonEmptySet")
    infix def flatMap[B](function: A => NonEmptySet[B]): Vector[B] =
      vector.withFilter(predicate).flatMap(element => function(element).toSet)

    @targetName("flatMapIterableOnce")
    infix def flatMap[B](function: A => IterableOnce[B]): Vector[B] = vector.withFilter(predicate).flatMap(function)

    @targetName("flatMapArray")
    infix def flatMap[B](function: A => Array[B]): Vector[B] =
      vector.withFilter(predicate).flatMap(element => ArraySeq.unsafeWrapArray(function(element)))

    @targetName("flatMapString")
    infix def flatMap(function: A => String): Vector[Char] =
      vector.withFilter(predicate).flatMap(element => new WrappedString(function(element)))

    infix def foreach[U](function: A => U): Unit = vector.withFilter(predicate).foreach(function)

    infix def withFilter(other: A => Boolean): WithFilter[A] =
      new WithFilter(vector, element => predicate(element) && other(element))
  }

  /** What `NonEmptyVec#flatMap` gives for a function returning `Inner`. A function to a non-empty vector or a non-empty
    * set gives a non-empty vector; one to any other collection, which may be empty, gives a plain `Vector`, and so does
    * one to an array or a string, which `Vector#flatMap` takes as collections too. The result's element type may be
    * wider than the function's, as with `Vector#flatMap`, when the call's expected type asks for it.
    *
    * A type class rather than three `flatMap` overloads: Scala chooses among overloaded extension methods by a lambda's
    * result type only when the call has an expected type, so `val pairs = for (a <- as; b <- bs) yield (a, b)` would
    * not compile. The price: `flatMap` takes two type arguments, the function's result type and its own, where
    * `Vector#flatMap` takes the element type alone. A one-argument overload beside it would be chosen for every call
    * without type arguments, and fail on a function to a non-empty collection.
    */
  @implicitNotFound("NonEmptyVec#flatMap needs a function returning a collection, but this one returns ${Inner}")
  sealed trait FlatMapResult[-Inner, Result] {
    private[nonempty] def flatMap[A](vector: Vector[A], function: A => Inner): Result
  }

  object FlatMapResult {

    given nonEmptyVec[B]: FlatMapResult[NonEmptyVec[B], NonEmptyVec[B]] =
      FromNonEmptyVec.asInstanceOf[FlatMapResult[NonEmptyVec[B], NonEmptyVec[B]]]

    given nonEmptySet[B]: FlatMapResult[NonEmptySet[B], NonEmptyVec[B]] =
      FromNonEmptySet.asInstanceOf[FlatMapResult[NonEmptySet[B], NonEmptyVec[B]]]

    given iterableOnce[B]: FlatMapResult[IterableOnce[B], Vector[B]] =
      FromIterableOnce.asInstanceOf[FlatMapResult[IterableOnce[B], Vector[B]]]

    // `Vector#flatMap` takes a function to `IterableOnce`, so Scala converts an array or a string the function returns.
    // The type class sees the function's own result type, unconverted: these two wrap it as that conversion does.
    given array[B]: FlatMapResult[Array[B], Vector[B]] = FromArray.asInstanceOf[FlatMapResult[Array[B], Vector[B]]]

    given string: FlatMapResult[String, Vector[Char]] = FromString

    // Stateless, so one shared instance each, cast to the element type as the standard library's `<:<.refl` is: no
    // allocation per call.
    private object FromNonEmptyVec extends FlatMapResult[NonEmptyVec[Any], NonEmptyVec[Any]] {
      private[nonempty] def flatMap[A](vector: Vector[A], function: A => NonEmptyVec[Any]): NonEmptyVec[Any] =
        vector.flatMap(function)
    }

    private object FromNonEmptySet extends FlatMapResult[NonEmptySet[Any], NonEmptyVec[Any]] {
      private[nonempty] def flatMap[A](vector: Vector[A], function: A => NonEmptySet[Any]): NonEmptyVec[Any] =
        vector.flatMap(element => function(element).toSet)
    }

    private object FromIterableOnce extends FlatMapResult[IterableOnce[Any], Vector[Any]] {
      private[nonempty] def flatMap[A](vector: Vector[A], function: A => IterableOnce[Any]): Vector[Any] =
        vector.flatMap(function)
    }

    // An `Array[Any]` erases to `Object`, not `Object[]`, so the shared instance takes an `Array[Int]` too.
    private object FromArray extends FlatMapResult[Array[Any], Vector[Any]] {
      private[nonempty] def flatMap[A](vector: Vector[A], function: A => Array[Any]): Vector[Any] =
        vector.flatMap(element => ArraySeq.unsafeWrapArray(function(element)))
    }

    private object FromString extends FlatMapResult[String, Vector[Char]] {
      private[nonempty] def flatMap[A](vector: Vector[A], function: A => String): Vector[Char] =
        vector.flatMap(element => new WrappedString(function(element)))
    }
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

      /** Every inner vector's elements, in order: never empty, since each inner vector has one. Takes the element type,
        * as `Vector#flatten` does.
        */
      def flatten[C >: B]: NonEmptyVec[C] = nested.flatten

      /** Rows to columns. Every row must have the same length, as `Vector#transpose` requires. */
      def transpose: NonEmptyVec[NonEmptyVec[B]] = nested.transpose
    }

    // A vector of non-empty sets flattens to a non-empty vector too.
    extension [B](nested: NonEmptyVec[NonEmptySet[B]]) {

      /** Every inner set's elements, set by set, in order: never empty, since each inner set has one. */
      @targetName("flattenNonEmptySets")
      def flatten[C >: B]: NonEmptyVec[C] = nested.flatMap(inner => inner.toSet[B])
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
      infix def to[C](factory: Factory[A, C]): C             = vector.to(factory)
      def iterator: Iterator[A]                              = vector.iterator
      def reverseIterator: Iterator[A]                       = vector.reverseIterator
      def view: IndexedSeqView[A]                            = vector.view

      // `Vector#lazyZip` types its source as the receiver's singleton, here a NonEmptyVec, which has no `BuildFrom`:
      // `lazyZip(...).map(...)` would not compile. The source is this very Vector, so widening it to one holds.
      infix def lazyZip[B](that: Iterable[B]): LazyZip2[A, B, Vector[A]] =
        vector.lazyZip(that).asInstanceOf[LazyZip2[A, B, Vector[A]]]

      def stepper[S <: Stepper[?]](using shape: StepperShape[A, S]): S & Stepper.EfficientSplit = vector.stepper

      // Element access and size

      infix def apply(index: Int): A                  = vector(index)
      def head: A                                     = vector.head
      def last: A                                     = vector.last
      def length: Int                                 = vector.length
      def size: Int                                   = vector.size
      def knownSize: Int                              = vector.knownSize
      infix def lengthCompare(length: Int): Int       = vector.lengthCompare(length)
      infix def lengthCompare(that: Iterable[?]): Int = vector.lengthCompare(that)
      def lengthIs: SizeCompareOps                    = vector.lengthIs
      infix def sizeCompare(otherSize: Int): Int      = vector.sizeCompare(otherSize)
      infix def sizeCompare(that: Iterable[?]): Int   = vector.sizeCompare(that)
      def sizeIs: SizeCompareOps                      = vector.sizeIs
      def indices: Range                              = vector.indices
      infix def isDefinedAt(index: Int): Boolean      = vector.isDefinedAt(index)
      def lift: Int => Option[A]                      = vector.lift

      // Growing and updating: the vector keeps at least the elements it had

      infix def appended[B >: A](element: B): NonEmptyVec[B]                  = vector.appended(element)
      def :+ [B >: A](element: B): NonEmptyVec[B]                             = vector :+ element
      infix def prepended[B >: A](element: B): NonEmptyVec[B]                 = vector.prepended(element)
      infix def appendedAll[B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]  = vector.appendedAll(suffix)
      def :++ [B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]               = vector :++ suffix
      def ++ [B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]                = vector ++ suffix
      infix def concat[B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]       = vector.concat(suffix)
      infix def prependedAll[B >: A](prefix: IterableOnce[B]): NonEmptyVec[B] = vector.prependedAll(prefix)
      infix def padTo[B >: A](length: Int, element: B): NonEmptyVec[B]        = vector.padTo(length, element)
      infix def updated[B >: A](index: Int, element: B): NonEmptyVec[B]       = vector.updated(index, element)

      /** Can replace every element with nothing, so the result may be empty. */
      infix def patch[B >: A](from: Int, other: IterableOnce[B], replaced: Int): Vector[B] =
        vector.patch(from, other, replaced)

      // Transforming: one result per element, or a reordering, keeps the vector non-empty

      infix def map[B](function: A => B): NonEmptyVec[B] = vector.map(function)

      /** Each element to a collection, concatenated in order. To a non-empty vector or set, never empty: a
        * `NonEmptyVec`. To any other collection, which may be empty: a plain `Vector`. [[FlatMapResult]] picks the
        * result type from the function's.
        */
      infix def flatMap[Inner, Result](function: A => Inner)(
        using flatMapResult: FlatMapResult[Inner, Result]
      ): Result =
        flatMapResult.flatMap(vector, function)

      def flatten[B](using toIterableOnce: A => IterableOnce[B]): Vector[B] = vector.flatten

      /** Rows to columns. Zero-width rows give no column, so the outer Vector may be empty; every column holds one
        * element per row, and there is a row, so each column is non-empty.
        */
      def transpose[B](using asIterable: A => Iterable[B]): Vector[NonEmptyVec[B]] = vector.transpose

      infix def collect[B](partialFunction: PartialFunction[A, B]): Vector[B] = vector.collect(partialFunction)

      def distinct: NonEmptyVec[A]                                                       = vector.distinct
      infix def distinctBy[B](function: A => B): NonEmptyVec[A]                          = vector.distinctBy(function)
      def reverse: NonEmptyVec[A]                                                        = vector.reverse
      def sorted[B >: A](using ordering: Ordering[B]): NonEmptyVec[A]                    = vector.sorted[B]
      infix def sortBy[B](function: A => B)(using ordering: Ordering[B]): NonEmptyVec[A] = vector.sortBy(function)
      infix def sortWith(lessThan: (A, A) => Boolean): NonEmptyVec[A]                    = vector.sortWith(lessThan)
      infix def tapEach[U](function: A => U): NonEmptyVec[A]                             = vector.tapEach(function)
      def zipWithIndex: NonEmptyVec[(A, Int)]                                            = vector.zipWithIndex

      /** Pairs up to the shorter side, which has an element too: never empty. */
      infix def zip[B](that: NonEmptyVec[B]): NonEmptyVec[(A, B)] = vector.zip(that)

      /** Pairs up to the shorter side, which has an element too: never empty. */
      infix def zip[B](that: NonEmptySet[B]): NonEmptyVec[(A, B)] = vector.zip(that.toSet)

      /** Pairs up to the shorter side, which may be empty. */
      infix def zip[B](that: IterableOnce[B]): Vector[(A, B)] = vector.zip(that)

      infix def zipAll[A1 >: A, B](that: Iterable[B], thisElement: A1, thatElement: B): NonEmptyVec[(A1, B)] =
        vector.zipAll(that, thisElement, thatElement)

      def unzip[A1, A2](using asPair: A => (A1, A2)): (NonEmptyVec[A1], NonEmptyVec[A2]) = vector.unzip

      def unzip3[A1, A2, A3](using asTriple: A => (A1, A2, A3)): (NonEmptyVec[A1], NonEmptyVec[A2], NonEmptyVec[A3]) =
        vector.unzip3

      infix def scan[B >: A](initial: B)(operation: (B, B) => B): NonEmptyVec[B] = vector.scan(initial)(operation)
      infix def scanLeft[B](initial: B)(operation: (B, A) => B): NonEmptyVec[B]  = vector.scanLeft(initial)(operation)
      infix def scanRight[B](initial: B)(operation: (A, B) => B): NonEmptyVec[B] = vector.scanRight(initial)(operation)

      // Grouping: every group, window and permutation holds an element

      infix def groupBy[K](key: A => K): Map[K, NonEmptyVec[A]] = vector.groupBy(key)

      infix def groupMap[K, B](key: A => K)(function: A => B): Map[K, NonEmptyVec[B]] = vector.groupMap(key)(function)

      infix def groupMapReduce[K, B](key: A => K)(function: A => B)(reduce: (B, B) => B): Map[K, B] =
        vector.groupMapReduce(key)(function)(reduce)

      infix def grouped(size: Int): Iterator[NonEmptyVec[A]]            = vector.grouped(size)
      infix def sliding(size: Int): Iterator[NonEmptyVec[A]]            = vector.sliding(size)
      infix def sliding(size: Int, step: Int): Iterator[NonEmptyVec[A]] = vector.sliding(size, step)
      def permutations: Iterator[NonEmptyVec[A]]                        = vector.permutations

      /** `combinations(0)` yields one empty combination. */
      infix def combinations(size: Int): Iterator[Vector[A]] = vector.combinations(size)

      /** The last tail is empty. */
      def tails: Iterator[Vector[A]] = vector.tails

      /** The last init is empty. */
      def inits: Iterator[Vector[A]] = vector.inits

      // Selecting: may keep nothing, so a plain Vector

      infix def withFilter(predicate: A => Boolean): WithFilter[A] = new WithFilter(vector, predicate)

      infix def filter(predicate: A => Boolean): Vector[A]                 = vector.filter(predicate)
      infix def filterNot(predicate: A => Boolean): Vector[A]              = vector.filterNot(predicate)
      infix def partition(predicate: A => Boolean): (Vector[A], Vector[A]) = vector.partition(predicate)
      infix def partitionMap[A1, A2](function: A => Either[A1, A2]): (Vector[A1], Vector[A2]) =
        vector.partitionMap(function)
      infix def span(predicate: A => Boolean): (Vector[A], Vector[A])       = vector.span(predicate)
      infix def splitAt(index: Int): (Vector[A], Vector[A])                 = vector.splitAt(index)
      infix def take(count: Int): Vector[A]                                 = vector.take(count)
      infix def takeRight(count: Int): Vector[A]                            = vector.takeRight(count)
      infix def takeWhile(predicate: A => Boolean): Vector[A]               = vector.takeWhile(predicate)
      infix def drop(count: Int): Vector[A]                                 = vector.drop(count)
      infix def dropRight(count: Int): Vector[A]                            = vector.dropRight(count)
      infix def dropWhile(predicate: A => Boolean): Vector[A]               = vector.dropWhile(predicate)
      infix def slice(from: Int, until: Int): Vector[A]                     = vector.slice(from, until)
      def tail: Vector[A]                                                   = vector.tail
      def init: Vector[A]                                                   = vector.init
      infix def diff[B >: A](that: scala.collection.Seq[B]): Vector[A]      = vector.diff(that)
      infix def intersect[B >: A](that: scala.collection.Seq[B]): Vector[A] = vector.intersect(that)

      // Folding and reducing: an element is always there, so no Option

      infix def fold[A1 >: A](initial: A1)(operation: (A1, A1) => A1): A1  = vector.fold(initial)(operation)
      infix def foldLeft[B](initial: B)(operation: (B, A) => B): B         = vector.foldLeft(initial)(operation)
      infix def foldRight[B](initial: B)(operation: (A, B) => B): B        = vector.foldRight(initial)(operation)
      infix def reduce[B >: A](operation: (B, B) => B): B                  = vector.reduce(operation)
      infix def reduceLeft[B >: A](operation: (B, A) => B): B              = vector.reduceLeft(operation)
      infix def reduceRight[B >: A](operation: (A, B) => B): B             = vector.reduceRight(operation)
      def max[B >: A](using ordering: Ordering[B]): A                      = vector.max[B]
      def min[B >: A](using ordering: Ordering[B]): A                      = vector.min[B]
      infix def maxBy[B](function: A => B)(using ordering: Ordering[B]): A = vector.maxBy(function)
      infix def minBy[B](function: A => B)(using ordering: Ordering[B]): A = vector.minBy(function)
      def sum[B >: A](using numeric: Numeric[B]): B                        = vector.sum[B]
      def product[B >: A](using numeric: Numeric[B]): B                    = vector.product[B]

      // Querying

      infix def count(predicate: A => Boolean): Int          = vector.count(predicate)
      infix def exists(predicate: A => Boolean): Boolean     = vector.exists(predicate)
      infix def forall(predicate: A => Boolean): Boolean     = vector.forall(predicate)
      infix def find(predicate: A => Boolean): Option[A]     = vector.find(predicate)
      infix def findLast(predicate: A => Boolean): Option[A] = vector.findLast(predicate)
      infix def collectFirst[B](partialFunction: PartialFunction[A, B]): Option[B] =
        vector.collectFirst(partialFunction)
      infix def foreach[U](function: A => U): Unit                                  = vector.foreach(function)
      infix def contains[A1 >: A](element: A1): Boolean                             = vector.contains(element)
      infix def containsSlice[B >: A](that: scala.collection.Seq[B]): Boolean       = vector.containsSlice(that)
      infix def sameElements[B >: A](that: IterableOnce[B]): Boolean                = vector.sameElements(that)
      infix def startsWith[B >: A](that: IterableOnce[B], offset: Int = 0): Boolean = vector.startsWith(that, offset)
      infix def endsWith[B >: A](that: Iterable[B]): Boolean                        = vector.endsWith(that)

      infix def corresponds[B](that: IterableOnce[B])(predicate: (A, B) => Boolean): Boolean =
        vector.corresponds(that)(predicate)

      infix def corresponds[B](that: scala.collection.Seq[B])(predicate: (A, B) => Boolean): Boolean =
        vector.corresponds(that)(predicate)

      infix def indexOf[B >: A](element: B): Int                                    = vector.indexOf(element)
      infix def indexOf[B >: A](element: B, from: Int): Int                         = vector.indexOf(element, from)
      infix def indexOfSlice[B >: A](that: scala.collection.Seq[B]): Int            = vector.indexOfSlice(that)
      infix def indexOfSlice[B >: A](that: scala.collection.Seq[B], from: Int): Int = vector.indexOfSlice(that, from)
      infix def indexWhere(predicate: A => Boolean): Int                            = vector.indexWhere(predicate)
      infix def indexWhere(predicate: A => Boolean, from: Int): Int                 = vector.indexWhere(predicate, from)
      infix def lastIndexOf[B >: A](element: B, end: Int = vector.length - 1): Int  = vector.lastIndexOf(element, end)
      infix def lastIndexOfSlice[B >: A](that: scala.collection.Seq[B]): Int        = vector.lastIndexOfSlice(that)
      infix def lastIndexOfSlice[B >: A](that: scala.collection.Seq[B], end: Int): Int =
        vector.lastIndexOfSlice(that, end)
      infix def lastIndexWhere(predicate: A => Boolean): Int           = vector.lastIndexWhere(predicate)
      infix def lastIndexWhere(predicate: A => Boolean, end: Int): Int = vector.lastIndexWhere(predicate, end)
      infix def segmentLength(predicate: A => Boolean): Int            = vector.segmentLength(predicate)
      infix def segmentLength(predicate: A => Boolean, from: Int): Int = vector.segmentLength(predicate, from)

      infix def search[B >: A](element: B)(using ordering: Ordering[B]): SearchResult = vector.search(element)

      infix def search[B >: A](element: B, from: Int, to: Int)(using ordering: Ordering[B]): SearchResult =
        vector.search(element, from, to)

      // Rendering and copying

      def mkString: String                                                      = vector.mkString
      infix def mkString(separator: String): String                             = vector.mkString(separator)
      infix def mkString(start: String, separator: String, end: String): String = vector.mkString(start, separator, end)
      infix def addString(builder: mutable.StringBuilder): builder.type         = vector.addString(builder)

      infix def addString(builder: mutable.StringBuilder, separator: String): builder.type =
        vector.addString(builder, separator)

      infix def addString(builder: mutable.StringBuilder, start: String, separator: String, end: String): builder.type =
        vector.addString(builder, start, separator, end)

      infix def copyToArray[B >: A](destination: Array[B]): Int             = vector.copyToArray(destination)
      infix def copyToArray[B >: A](destination: Array[B], start: Int): Int = vector.copyToArray(destination, start)

      infix def copyToArray[B >: A](destination: Array[B], start: Int, length: Int): Int =
        vector.copyToArray(destination, start, length)

      // The vector as a partial function from index to element

      infix def andThen[C](function: A => C): PartialFunction[Int, C]             = vector.andThen(function)
      infix def compose[S](function: S => Int): S => A                            = vector.compose(function)
      infix def runWith[U](action: A => U): Int => Boolean                        = vector.runWith(action)
      def elementWise: PartialFunction.ElementWiseExtractor[Int, A]               = vector.elementWise
      infix def applyOrElse[A1 <: Int, B1 >: A](index: A1, default: A1 => B1): B1 = vector.applyOrElse(index, default)

      infix def andThen[C](partialFunction: PartialFunction[A, C]): PartialFunction[Int, C] =
        vector.andThen(partialFunction)

      infix def compose[R](partialFunction: PartialFunction[R, Int]): PartialFunction[R, A] =
        vector.compose(partialFunction)

      infix def orElse[A1 <: Int, B1 >: A](that: PartialFunction[A1, B1]): PartialFunction[A1, B1] =
        vector.orElse(that)

      infix def unapply(index: Int): Option[A] = vector.unapply(index)
    }
  }
}
