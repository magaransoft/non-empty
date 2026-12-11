package com.magaran.nonempty

import scala.annotation.targetName
import scala.annotation.unchecked.uncheckedVariance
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
  * A final class around a `Vector`, extending no collection trait: it is not a `Vector`, a `Seq` or an `Iterable`, so
  * a method that takes one of those receives `.toVector`, which is the wrapped vector itself, no copy. There is no
  * implicit conversion. The standard traits would bring the methods this type leaves out, and fix the result type of
  * operators such as `:+` and `++`, which are final there, to a plain collection.
  *
  * Every public `Vector` method is a member of the same name, with the most precise result type the non-emptiness
  * allows. One that provably keeps an element returns a `NonEmptyVec` (`map`, `distinct`, `sortBy`, `appended`, ...);
  * one that can remove every element returns a plain `Vector` (`filter`, `tail`, `drop`, ...). `flatten` and
  * `transpose` depend on the element type, which a member cannot specialize on, so they are extension methods in the
  * companion. Methods that only make sense on a collection that may be empty are not offered: `isEmpty`, `nonEmpty`,
  * `headOption`, `lastOption`, `maxOption`, `minOption`, `maxByOption`, `minByOption`, `reduceOption`,
  * `reduceLeftOption`, `reduceRightOption`. Deprecated `Vector` methods are not offered either.
  */
@SerialVersionUID(1L)
final class NonEmptyVec[+A] private (private[nonempty] val vector: Vector[A]) extends Serializable {

  // Equality and rendering

  /** Equal to another non-empty vector with the same elements in the same order. Never equal to a plain `Vector`,
    * which is not equal to a `NonEmptyVec` either: compare through `toVector`.
    */
  infix override def equals(other: Any): Boolean = other match {
    case that: NonEmptyVec[?] => vector.equals(that.vector)
    case _                    => false
  }

  override def hashCode(): Int = vector.hashCode

  override def toString(): String = vector.mkString("NonEmptyVec(", ", ", ")")

  // Leaving the type

  /** The elements as a plain `Vector`: the wrapped vector itself, no copy. */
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

  // `Vector#lazyZip` types its source as the receiver's singleton, the wrapped vector, which `lazyZip(...).map(...)`
  // rebuilds as a Vector. Its type is that very Vector, so widening it to one holds. `LazyZip2` is invariant in its
  // source type, which a covariant `A` may not appear in; the source is only read, and a `Vector[A]` it is, by
  // `Vector`'s own covariance, whatever narrower type the elements have.
  infix def lazyZip[B](that: Iterable[B]): LazyZip2[A, B, Vector[A @uncheckedVariance]] =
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

  infix def appended[B >: A](element: B): NonEmptyVec[B]  = new NonEmptyVec(vector.appended(element))
  def :+ [B >: A](element: B): NonEmptyVec[B]             = new NonEmptyVec(vector :+ element)
  infix def prepended[B >: A](element: B): NonEmptyVec[B] = new NonEmptyVec(vector.prepended(element))

  /** `element` followed by the vector: right-associative, `element +: vector`. */
  def +: [B >: A](element: B): NonEmptyVec[B] = new NonEmptyVec(element +: vector)

  infix def appendedAll[B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]  = new NonEmptyVec(vector.appendedAll(suffix))
  def :++ [B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]               = new NonEmptyVec(vector :++ suffix)
  def ++ [B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]                = new NonEmptyVec(vector ++ suffix)
  infix def concat[B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]       = new NonEmptyVec(vector.concat(suffix))
  infix def prependedAll[B >: A](prefix: IterableOnce[B]): NonEmptyVec[B] = new NonEmptyVec(vector.prependedAll(prefix))

  /** `prefix`'s elements followed by the vector's: right-associative, `prefix ++: vector`. */
  def ++: [B >: A](prefix: IterableOnce[B]): NonEmptyVec[B] = new NonEmptyVec(prefix ++: vector)

  infix def padTo[B >: A](length: Int, element: B): NonEmptyVec[B]  = new NonEmptyVec(vector.padTo(length, element))
  infix def updated[B >: A](index: Int, element: B): NonEmptyVec[B] = new NonEmptyVec(vector.updated(index, element))

  /** Can replace every element with nothing, so the result may be empty. */
  infix def patch[B >: A](from: Int, other: IterableOnce[B], replaced: Int): Vector[B] =
    vector.patch(from, other, replaced)

  // Transforming: one result per element, or a reordering, keeps the vector non-empty

  infix def map[B](function: A => B): NonEmptyVec[B] = new NonEmptyVec(vector.map(function))

  /** Each element to a collection, concatenated in order: may be empty, so a plain `Vector`. */
  infix def flatMap[B](function: A => IterableOnce[B]): Vector[B] = vector.flatMap(function)

  /** Each element to a non-empty vector, concatenated in order: never empty. */
  @targetName("flatMapNonEmptyVec")
  infix def flatMap[B](function: A => NonEmptyVec[B]): NonEmptyVec[B] =
    new NonEmptyVec(vector.flatMap(element => function(element).vector))

  /** Each element to a non-empty set, concatenated set by set: never empty. The sets' element type may be narrower
    * than the result's, as `Vector#flatMap` allows.
    */
  @targetName("flatMapNonEmptySet")
  infix def flatMap[B](function: A => NonEmptySet[? <: B]): NonEmptyVec[B] =
    new NonEmptyVec(vector.flatMap[B](element => function(element).set))

  // `Vector#flatMap` takes a function to `IterableOnce`, so Scala converts an array or a string the function returns,
  // branch by branch. An overloaded method converts no function result, so these two take them as `Vector#flatMap`'s
  // conversion does: an array, alone or on some branches beside collections on others, and a string, at `Char` or a
  // wider element type.

  @targetName("flatMapArrayOrCollection")
  infix def flatMap[B](function: A => Array[? <: B] | IterableOnce[B]): Vector[B] =
    vector.flatMap[B](element => NonEmptyVec.collectionOf(function(element)))

  @targetName("flatMapString")
  infix def flatMap[B >: Char](function: A => String): Vector[B] =
    vector.flatMap[B](element => new WrappedString(function(element)))

  infix def collect[B](partialFunction: PartialFunction[A, B]): Vector[B] = vector.collect(partialFunction)

  def distinct: NonEmptyVec[A]                                    = new NonEmptyVec(vector.distinct)
  infix def distinctBy[B](function: A => B): NonEmptyVec[A]       = new NonEmptyVec(vector.distinctBy(function))
  def reverse: NonEmptyVec[A]                                     = new NonEmptyVec(vector.reverse)
  def sorted[B >: A](using ordering: Ordering[B]): NonEmptyVec[A] = new NonEmptyVec(vector.sorted[B])

  infix def sortBy[B](function: A => B)(using ordering: Ordering[B]): NonEmptyVec[A] =
    new NonEmptyVec(vector.sortBy(function))

  infix def sortWith(lessThan: (A, A) => Boolean): NonEmptyVec[A] = new NonEmptyVec(vector.sortWith(lessThan))
  infix def tapEach[U](function: A => U): NonEmptyVec[A]          = new NonEmptyVec(vector.tapEach(function))
  def zipWithIndex: NonEmptyVec[(A, Int)]                         = new NonEmptyVec(vector.zipWithIndex)

  /** Pairs up to the shorter side, which has an element too: never empty. */
  infix def zip[B](that: NonEmptyVec[B]): NonEmptyVec[(A, B)] = new NonEmptyVec(vector.zip(that.vector))

  /** Pairs up to the shorter side, which has an element too: never empty. */
  infix def zip[B](that: NonEmptySet[? <: B]): NonEmptyVec[(A, B)] = new NonEmptyVec(vector.zip[B](that.set))

  /** Pairs up to the shorter side, which may be empty. */
  infix def zip[B](that: IterableOnce[B]): Vector[(A, B)] = vector.zip(that)

  infix def zipAll[A1 >: A, B](that: Iterable[B], thisElement: A1, thatElement: B): NonEmptyVec[(A1, B)] =
    new NonEmptyVec(vector.zipAll(that, thisElement, thatElement))

  def unzip[A1, A2](using asPair: A => (A1, A2)): (NonEmptyVec[A1], NonEmptyVec[A2]) = {
    val (lefts, rights) = vector.unzip
    (new NonEmptyVec(lefts), new NonEmptyVec(rights))
  }

  def unzip3[A1, A2, A3](using asTriple: A => (A1, A2, A3)): (NonEmptyVec[A1], NonEmptyVec[A2], NonEmptyVec[A3]) = {
    val (firsts, seconds, thirds) = vector.unzip3
    (new NonEmptyVec(firsts), new NonEmptyVec(seconds), new NonEmptyVec(thirds))
  }

  infix def scan[B >: A](initial: B)(operation: (B, B) => B): NonEmptyVec[B] =
    new NonEmptyVec(vector.scan(initial)(operation))

  infix def scanLeft[B](initial: B)(operation: (B, A) => B): NonEmptyVec[B] =
    new NonEmptyVec(vector.scanLeft(initial)(operation))

  infix def scanRight[B](initial: B)(operation: (A, B) => B): NonEmptyVec[B] =
    new NonEmptyVec(vector.scanRight(initial)(operation))

  // Grouping: every group, window and permutation holds an element

  infix def groupBy[K](key: A => K): Map[K, NonEmptyVec[A]] =
    vector.groupBy(key).transform((_, group) => new NonEmptyVec(group))

  infix def groupMap[K, B](key: A => K)(function: A => B): Map[K, NonEmptyVec[B]] =
    vector.groupMap(key)(function).transform((_, group) => new NonEmptyVec(group))

  infix def groupMapReduce[K, B](key: A => K)(function: A => B)(reduce: (B, B) => B): Map[K, B] =
    vector.groupMapReduce(key)(function)(reduce)

  infix def grouped(size: Int): Iterator[NonEmptyVec[A]] = vector.grouped(size).map(new NonEmptyVec(_))
  infix def sliding(size: Int): Iterator[NonEmptyVec[A]] = vector.sliding(size).map(new NonEmptyVec(_))

  infix def sliding(size: Int, step: Int): Iterator[NonEmptyVec[A]] =
    vector.sliding(size, step).map(new NonEmptyVec(_))

  def permutations: Iterator[NonEmptyVec[A]] = vector.permutations.map(new NonEmptyVec(_))

  /** `combinations(0)` yields one empty combination. */
  infix def combinations(size: Int): Iterator[Vector[A]] = vector.combinations(size)

  /** The last tail is empty. */
  def tails: Iterator[Vector[A]] = vector.tails

  /** The last init is empty. */
  def inits: Iterator[Vector[A]] = vector.inits

  // Selecting: may keep nothing, so a plain Vector

  infix def withFilter(predicate: A => Boolean): NonEmptyVec.WithFilter[A] =
    new NonEmptyVec.WithFilter(vector, predicate)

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

  infix def collectFirst[B](partialFunction: PartialFunction[A, B]): Option[B] = vector.collectFirst(partialFunction)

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
  infix def lastIndexOf[B >: A](element: B, end: Int = length - 1): Int         = vector.lastIndexOf(element, end)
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

  infix def orElse[A1 <: Int, B1 >: A](that: PartialFunction[A1, B1]): PartialFunction[A1, B1] = vector.orElse(that)

  infix def unapply(index: Int): Option[A] = vector.unapply(index)
}

object NonEmptyVec {

  /** The vector of `element` followed by `elements`. */
  def apply[A](element: A, elements: A*): NonEmptyVec[A] =
    new NonEmptyVec(Vector.newBuilder[A].addOne(element).addAll(elements).result())

  /** `elements` as a non-empty vector, or `None` when there are none. A `Vector` is reused, not copied. */
  def parse[A](elements: IterableOnce[A]): Option[NonEmptyVec[A]] = {
    val vector = Vector.from(elements)
    if (vector.isEmpty) None else Some(new NonEmptyVec(vector))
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
    else new NonEmptyVec(vector)
  }

  /** `vector` as a non-empty vector, unchecked: for this library's own code, where non-emptiness is already proven. */
  private[nonempty] def assumeNonEmpty[A](vector: Vector[A]): NonEmptyVec[A] = new NonEmptyVec(vector)

  /** A `flatMap` function's result as the collection the standard `flatMap` takes: an array wrapped without a copy, as
    * the standard conversion wraps it, any other collection as it is. Shared by both types and their `WithFilter`s.
    */
  private[nonempty] def collectionOf[B](result: Array[? <: B] | IterableOnce[B]): IterableOnce[B] = result match {
    case array: Array[? <: B]      => ArraySeq.unsafeWrapArray(array)
    case elements: IterableOnce[B] => elements
  }

  given nonEmptyVecCanEqual[A, B](using CanEqual[A, B]): CanEqual[NonEmptyVec[A], NonEmptyVec[B]] = CanEqual.derived

  // `flatten` and `transpose` depend on the element type, which a member cannot specialize on: overloads that differ
  // only in a context parameter are ambiguous. So they are extensions on the receivers they serve, found here, in the
  // companion. The class declares no member of either name, which would hide them.

  // A vector of non-empty vectors keeps both levels non-empty.
  extension [B](nested: NonEmptyVec[NonEmptyVec[B]]) {

    /** Every inner vector's elements, in order: never empty, since each inner vector has one. Takes the element type,
      * as `Vector#flatten` does.
      */
    def flatten[C >: B]: NonEmptyVec[C] = new NonEmptyVec(nested.vector.flatMap(_.vector))

    /** Rows to columns. Every row must have the same length, as `Vector#transpose` requires. */
    def transpose: NonEmptyVec[NonEmptyVec[B]] =
      new NonEmptyVec(nested.vector.map(_.vector).transpose.map(new NonEmptyVec(_)))
  }

  // A vector of non-empty sets flattens to a non-empty vector too. Its sets may hold different element types: sets are
  // invariant, so a vector of a `NonEmptySet[Pen]` and a `NonEmptySet[Sheet]` holds sets of a bounded wildcard type,
  // which the wildcard accepts, as `Vector#flatten` accepts any set it can read as an `IterableOnce[B]`.
  extension [B](nested: NonEmptyVec[NonEmptySet[? <: B]]) {

    /** Every inner set's elements, set by set, in order: never empty, since each inner set has one. Takes the element
      * type, as `Vector#flatten` does.
      */
    @targetName("flattenNonEmptySets")
    def flatten[C >: B]: NonEmptyVec[C] = new NonEmptyVec(nested.vector.flatMap[C](_.set))
  }

  extension [A](elements: NonEmptyVec[A]) {

    /** Every inner collection's elements, in order: may be empty, so a plain `Vector`. */
    def flatten[B](using toIterableOnce: A => IterableOnce[B]): Vector[B] = elements.vector.flatten

    /** Rows to columns. Zero-width rows give no column, so the outer Vector may be empty; every column holds one
      * element per row, and there is a row, so each column is non-empty.
      */
    def transpose[B](using asIterable: A => Iterable[B]): Vector[NonEmptyVec[B]] =
      elements.vector.transpose.map(new NonEmptyVec(_))
  }

  /** What a guard in a `for` comprehension yields: a standard `WithFilter` over `Vector`, so it goes where the
    * standard view goes and serializes as it does, with `flatMap` also taking a function to a non-empty vector or set,
    * as `NonEmptyVec#flatMap` does, so a non-empty generator can follow the guard. A guard can drop every element, so
    * every result is a plain `Vector`. An array or string generator, or one that is an array on some branches, works
    * as on a `Vector`: overloads of their own, since an overloaded method applies no conversion to the function's
    * result.
    */
  @SerialVersionUID(1L)
  final class WithFilter[+A] private[NonEmptyVec] (vector: Vector[A], predicate: A => Boolean)
      extends scala.collection.WithFilter[A, Vector] {

    infix def map[B](function: A => B): Vector[B] = vector.withFilter(predicate).map(function)

    // The standard view's own `flatMap`, so the only overload that keeps the JVM name.
    infix def flatMap[B](function: A => IterableOnce[B]): Vector[B] = vector.withFilter(predicate).flatMap(function)

    @targetName("flatMapNonEmptyVec")
    infix def flatMap[B](function: A => NonEmptyVec[B]): Vector[B] =
      vector.withFilter(predicate).flatMap(element => function(element).vector)

    @targetName("flatMapNonEmptySet")
    infix def flatMap[B](function: A => NonEmptySet[? <: B]): Vector[B] =
      vector.withFilter(predicate).flatMap[B](element => function(element).set)

    @targetName("flatMapArrayOrCollection")
    infix def flatMap[B](function: A => Array[? <: B] | IterableOnce[B]): Vector[B] =
      vector.withFilter(predicate).flatMap[B](element => collectionOf(function(element)))

    @targetName("flatMapString")
    infix def flatMap[B >: Char](function: A => String): Vector[B] =
      vector.withFilter(predicate).flatMap[B](element => new WrappedString(function(element)))

    infix def foreach[U](function: A => U): Unit = vector.withFilter(predicate).foreach(function)

    infix def withFilter(other: A => Boolean): WithFilter[A] =
      new WithFilter(vector, element => predicate(element) && other(element))
  }
}
