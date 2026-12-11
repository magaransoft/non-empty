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

import com.magaran.nonempty.NonEmptyIterableOnce.unwrapped

/** A `Vector` that holds at least one element.
  *
  * A final class around a `Vector`, and an `IterableOnce` through its one parent, [[NonEmptyIterableOnce]]: it goes
  * wherever the standard library takes an `IterableOnce`. Its parent adds no method of its own, only compile-time
  * refusals of the deprecated ones every `IterableOnce` gets. It is not a `Vector`, a `Seq` or an `Iterable`, so a
  * method that takes one of those receives `.toVector`, which is the wrapped vector itself, no copy. There is no
  * implicit conversion. Those traits would bring the methods this type leaves out, and fix the result type of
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
final class NonEmptyVec[+A] private (private[nonempty] val vector: Vector[A]) extends NonEmptyIterableOnce[A] {

  private[nonempty] def elements: Iterable[A] = vector

  // Equality and rendering

  /** Equal to another non-empty vector with the same elements in the same order. Never equal to a plain `Vector`,
    * which is not equal to a `NonEmptyVec` either: compare through `toVector`.
    */
  infix override def equals(o: Any): Boolean = o match {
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

  def toSeq: Vector[A]                               = vector
  def toIndexedSeq: IndexedSeq[A]                    = vector
  def toArray[B >: A: ClassTag]: Array[B]            = vector.toArray[B]
  def toBuffer[B >: A]: mutable.Buffer[B]            = vector.toBuffer[B]
  def toMap[K, V](using ev: A <:< (K, V)): Map[K, V] = vector.toMap
  infix def to[C](factory: Factory[A, C]): C         = vector.to(factory)
  def iterator: Iterator[A]                          = vector.iterator
  def reverseIterator: Iterator[A]                   = vector.reverseIterator
  def view: IndexedSeqView[A]                        = vector.view

  // `Vector#lazyZip` types its source as the receiver's singleton, the wrapped vector, which `lazyZip(...).map(...)`
  // rebuilds as a Vector. Its type is that very Vector, so widening it to one holds. `LazyZip2` is invariant in its
  // source type, which a covariant `A` may not appear in; the source is only read, and a `Vector[A]` it is, by
  // `Vector`'s own covariance, whatever narrower type the elements have.
  infix def lazyZip[B](that: Iterable[B]): LazyZip2[A, B, Vector[A @uncheckedVariance]] =
    vector.lazyZip(that).asInstanceOf[LazyZip2[A, B, Vector[A]]]

  override def stepper[S <: Stepper[?]](using shape: StepperShape[A, S]): S & Stepper.EfficientSplit = vector.stepper

  // Element access and size

  infix def apply(i: Int): A                      = vector(i)
  def head: A                                     = vector.head
  def last: A                                     = vector.last
  def length: Int                                 = vector.length
  def size: Int                                   = vector.size
  override def knownSize: Int                     = vector.knownSize
  infix def lengthCompare(len: Int): Int          = vector.lengthCompare(len)
  infix def lengthCompare(that: Iterable[?]): Int = vector.lengthCompare(that)
  def lengthIs: SizeCompareOps                    = vector.lengthIs
  infix def sizeCompare(otherSize: Int): Int      = vector.sizeCompare(otherSize)
  infix def sizeCompare(that: Iterable[?]): Int   = vector.sizeCompare(that)
  def sizeIs: SizeCompareOps                      = vector.sizeIs
  def indices: Range                              = vector.indices
  infix def isDefinedAt(idx: Int): Boolean        = vector.isDefinedAt(idx)
  def lift: Int => Option[A]                      = vector.lift

  // Growing and updating: the vector keeps at least the elements it had

  infix def appended[B >: A](elem: B): NonEmptyVec[B]  = new NonEmptyVec(vector.appended(elem))
  def :+ [B >: A](elem: B): NonEmptyVec[B]             = new NonEmptyVec(vector :+ elem)
  infix def prepended[B >: A](elem: B): NonEmptyVec[B] = new NonEmptyVec(vector.prepended(elem))

  /** `element` followed by the vector: right-associative, `element +: vector`. */
  def +: [B >: A](elem: B): NonEmptyVec[B] = new NonEmptyVec(elem +: vector)

  infix def appendedAll[B >: A](suffix: IterableOnce[B]): NonEmptyVec[B] = new NonEmptyVec(
    vector.appendedAll(unwrapped(suffix))
  )
  def :++ [B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]         = new NonEmptyVec(vector :++ unwrapped(suffix))
  def ++ [B >: A](suffix: IterableOnce[B]): NonEmptyVec[B]          = new NonEmptyVec(vector ++ unwrapped(suffix))
  infix def concat[B >: A](suffix: IterableOnce[B]): NonEmptyVec[B] = new NonEmptyVec(vector.concat(unwrapped(suffix)))
  infix def prependedAll[B >: A](prefix: IterableOnce[B]): NonEmptyVec[B] = new NonEmptyVec(
    vector.prependedAll(unwrapped(prefix))
  )

  /** `prefix`'s elements followed by the vector's: right-associative, `prefix ++: vector`. */
  def ++: [B >: A](prefix: IterableOnce[B]): NonEmptyVec[B] = new NonEmptyVec(unwrapped(prefix) ++: vector)

  infix def padTo[B >: A](len: Int, elem: B): NonEmptyVec[B]     = new NonEmptyVec(vector.padTo(len, elem))
  infix def updated[B >: A](index: Int, elem: B): NonEmptyVec[B] = new NonEmptyVec(vector.updated(index, elem))

  /** Can replace every element with nothing, so the result may be empty. */
  infix def patch[B >: A](from: Int, other: IterableOnce[B], replaced: Int): Vector[B] =
    vector.patch(from, unwrapped(other), replaced)

  /** Replaces with a non-empty vector or set, whose elements are all inserted, whatever `from` and `replaced` remove:
    * never empty.
    */
  infix def patch[B >: A](from: Int, other: NonEmptyIterableOnce[B], replaced: Int): NonEmptyVec[B] =
    new NonEmptyVec(vector.patch(from, other.elements, replaced))

  // `Vector#patch` is not overloaded, so Scala types a replacement such as `if (c) Array(n) else List(m)` against
  // `IterableOnce` and converts its array or string branch. These are overloaded, so Scala types it on its own, as
  // `Array[Int] | List[Int]`: these two take such unions, a string's with `Char` as an element type's lower bound.

  @targetName("patchArrayOrCollection")
  infix def patch[B >: A](from: Int, other: Array[? <: B] | IArray[B] | IterableOnce[B], replaced: Int): Vector[B] =
    vector.patch(from, NonEmptyVec.collectionOf(other), replaced)

  @targetName("patchStringOrCollection")
  infix def patch[B >: A | Char](
    from: Int,
    other: String | Array[? <: B] | IArray[B] | IterableOnce[B],
    replaced: Int
  ): Vector[B] =
    vector.patch(from, NonEmptyVec.collectionOrString(other), replaced)

  // Transforming: one result per element, or a reordering, keeps the vector non-empty

  infix def map[B](f: A => B): NonEmptyVec[B] = new NonEmptyVec(vector.map(f))

  /** Each element to a collection, concatenated in order: may be empty, so a plain `Vector`. */
  infix def flatMap[B](f: A => IterableOnce[B]): Vector[B] = vector.flatMap(element => unwrapped(f(element)))

  /** Each element to a non-empty vector or set, concatenated in order: never empty. Their element type may be narrower
    * than the result's, as `Vector#flatMap` allows.
    */
  @targetName("flatMapNonEmptyIterableOnce")
  infix def flatMap[B](f: A => NonEmptyIterableOnce[B]): NonEmptyVec[B] =
    new NonEmptyVec(vector.flatMap(element => f(element).elements))

  // `Vector#flatMap` takes a function to `IterableOnce`, so Scala converts an array or a string the function returns,
  // branch by branch. An overloaded method converts no function result, so these two take them as `Vector#flatMap`'s
  // conversion does, alone or on some branches beside collections on others. A string's elements are `Char`s, so the
  // overload that takes one has `Char` as the element type's lower bound; the other has none, so an array of `Int`s
  // stays a vector of `Int`s: it is the more specific of the two, and is chosen when both apply.

  @targetName("flatMapArrayOrCollection")
  infix def flatMap[B](f: A => Array[? <: B] | IArray[B] | IterableOnce[B]): Vector[B] =
    vector.flatMap[B](element => NonEmptyVec.collectionOf(f(element)))

  @targetName("flatMapStringOrCollection")
  infix def flatMap[B >: Char](f: A => String | Array[? <: B] | IArray[B] | IterableOnce[B]): Vector[B] =
    vector.flatMap[B](element => NonEmptyVec.collectionOrString(f(element)))

  infix def collect[B](pf: PartialFunction[A, B]): Vector[B] = vector.collect(pf)

  def distinct: NonEmptyVec[A]                               = new NonEmptyVec(vector.distinct)
  infix def distinctBy[B](f: A => B): NonEmptyVec[A]         = new NonEmptyVec(vector.distinctBy(f))
  def reverse: NonEmptyVec[A]                                = new NonEmptyVec(vector.reverse)
  def sorted[B >: A](using ord: Ordering[B]): NonEmptyVec[A] = new NonEmptyVec(vector.sorted[B])

  infix def sortBy[B](f: A => B)(using ord: Ordering[B]): NonEmptyVec[A] =
    new NonEmptyVec(vector.sortBy(f))

  infix def sortWith(lt: (A, A) => Boolean): NonEmptyVec[A] = new NonEmptyVec(vector.sortWith(lt))
  infix def tapEach[U](f: A => U): NonEmptyVec[A]           = new NonEmptyVec(vector.tapEach(f))
  def zipWithIndex: NonEmptyVec[(A, Int)]                   = new NonEmptyVec(vector.zipWithIndex)

  /** Pairs up to the shorter side, a non-empty vector or set, which has an element too: never empty. */
  infix def zip[B](that: NonEmptyIterableOnce[B]): NonEmptyVec[(A, B)] = new NonEmptyVec(vector.zip(that.elements))

  /** Pairs up to the shorter side, which may be empty. */
  infix def zip[B](that: IterableOnce[B]): Vector[(A, B)] = vector.zip(unwrapped(that))

  // An argument such as `if (c) Array(n) else List(m)`, typed on its own since `zip` is overloaded, as `patch` takes.

  @targetName("zipArrayOrCollection")
  infix def zip[B](that: Array[? <: B] | IArray[B] | IterableOnce[B]): Vector[(A, B)] =
    vector.zip(NonEmptyVec.collectionOf(that))

  @targetName("zipStringOrCollection")
  infix def zip[B >: Char](that: String | Array[? <: B] | IArray[B] | IterableOnce[B]): Vector[(A, B)] =
    vector.zip(NonEmptyVec.collectionOrString(that))

  infix def zipAll[A1 >: A, B](that: Iterable[B], thisElem: A1, thatElem: B): NonEmptyVec[(A1, B)] =
    new NonEmptyVec(vector.zipAll(that, thisElem, thatElem))

  def unzip[A1, A2](using asPair: A => (A1, A2)): (NonEmptyVec[A1], NonEmptyVec[A2]) = {
    val (lefts, rights) = vector.unzip
    (new NonEmptyVec(lefts), new NonEmptyVec(rights))
  }

  def unzip3[A1, A2, A3](using asTriple: A => (A1, A2, A3)): (NonEmptyVec[A1], NonEmptyVec[A2], NonEmptyVec[A3]) = {
    val (firsts, seconds, thirds) = vector.unzip3
    (new NonEmptyVec(firsts), new NonEmptyVec(seconds), new NonEmptyVec(thirds))
  }

  infix def scan[B >: A](z: B)(op: (B, B) => B): NonEmptyVec[B] =
    new NonEmptyVec(vector.scan(z)(op))

  infix def scanLeft[B](z: B)(op: (B, A) => B): NonEmptyVec[B] =
    new NonEmptyVec(vector.scanLeft(z)(op))

  infix def scanRight[B](z: B)(op: (A, B) => B): NonEmptyVec[B] =
    new NonEmptyVec(vector.scanRight(z)(op))

  // Grouping: every group, window and permutation holds an element

  infix def groupBy[K](f: A => K): Map[K, NonEmptyVec[A]] =
    vector.groupBy(f).transform((_, group) => new NonEmptyVec(group))

  infix def groupMap[K, B](key: A => K)(f: A => B): Map[K, NonEmptyVec[B]] =
    vector.groupMap(key)(f).transform((_, group) => new NonEmptyVec(group))

  infix def groupMapReduce[K, B](key: A => K)(f: A => B)(reduce: (B, B) => B): Map[K, B] =
    vector.groupMapReduce(key)(f)(reduce)

  infix def grouped(size: Int): Iterator[NonEmptyVec[A]] = vector.grouped(size).map(new NonEmptyVec(_))
  infix def sliding(size: Int): Iterator[NonEmptyVec[A]] = vector.sliding(size).map(new NonEmptyVec(_))

  infix def sliding(size: Int, step: Int): Iterator[NonEmptyVec[A]] =
    vector.sliding(size, step).map(new NonEmptyVec(_))

  def permutations: Iterator[NonEmptyVec[A]] = vector.permutations.map(new NonEmptyVec(_))

  /** `combinations(0)` yields one empty combination. */
  infix def combinations(n: Int): Iterator[Vector[A]] = vector.combinations(n)

  /** The last tail is empty. */
  def tails: Iterator[Vector[A]] = vector.tails

  /** The last init is empty. */
  def inits: Iterator[Vector[A]] = vector.inits

  // Selecting: may keep nothing, so a plain Vector

  infix def withFilter(p: A => Boolean): NonEmptyVec.WithFilter[A] =
    new NonEmptyVec.WithFilter(vector, p)

  infix def filter(pred: A => Boolean): Vector[A]              = vector.filter(pred)
  infix def filterNot(pred: A => Boolean): Vector[A]           = vector.filterNot(pred)
  infix def partition(p: A => Boolean): (Vector[A], Vector[A]) = vector.partition(p)

  infix def partitionMap[A1, A2](f: A => Either[A1, A2]): (Vector[A1], Vector[A2]) =
    vector.partitionMap(f)

  infix def span(p: A => Boolean): (Vector[A], Vector[A])               = vector.span(p)
  infix def splitAt(n: Int): (Vector[A], Vector[A])                     = vector.splitAt(n)
  infix def take(n: Int): Vector[A]                                     = vector.take(n)
  infix def takeRight(n: Int): Vector[A]                                = vector.takeRight(n)
  infix def takeWhile(p: A => Boolean): Vector[A]                       = vector.takeWhile(p)
  infix def drop(n: Int): Vector[A]                                     = vector.drop(n)
  infix def dropRight(n: Int): Vector[A]                                = vector.dropRight(n)
  infix def dropWhile(p: A => Boolean): Vector[A]                       = vector.dropWhile(p)
  infix def slice(from: Int, until: Int): Vector[A]                     = vector.slice(from, until)
  def tail: Vector[A]                                                   = vector.tail
  def init: Vector[A]                                                   = vector.init
  infix def diff[B >: A](that: scala.collection.Seq[B]): Vector[A]      = vector.diff(that)
  infix def intersect[B >: A](that: scala.collection.Seq[B]): Vector[A] = vector.intersect(that)

  // Folding and reducing: an element is always there, so no Option

  infix def fold[A1 >: A](z: A1)(op: (A1, A1) => A1): A1   = vector.fold(z)(op)
  infix def foldLeft[B](z: B)(op: (B, A) => B): B          = vector.foldLeft(z)(op)
  infix def foldRight[B](z: B)(op: (A, B) => B): B         = vector.foldRight(z)(op)
  infix def reduce[B >: A](op: (B, B) => B): B             = vector.reduce(op)
  infix def reduceLeft[B >: A](op: (B, A) => B): B         = vector.reduceLeft(op)
  infix def reduceRight[B >: A](op: (A, B) => B): B        = vector.reduceRight(op)
  def max[B >: A](using ord: Ordering[B]): A               = vector.max[B]
  def min[B >: A](using ord: Ordering[B]): A               = vector.min[B]
  infix def maxBy[B](f: A => B)(using ord: Ordering[B]): A = vector.maxBy(f)
  infix def minBy[B](f: A => B)(using ord: Ordering[B]): A = vector.minBy(f)
  def sum[B >: A](using num: Numeric[B]): B                = vector.sum[B]
  def product[B >: A](using num: Numeric[B]): B            = vector.product[B]

  // Querying

  infix def count(p: A => Boolean): Int          = vector.count(p)
  infix def exists(p: A => Boolean): Boolean     = vector.exists(p)
  infix def forall(p: A => Boolean): Boolean     = vector.forall(p)
  infix def find(p: A => Boolean): Option[A]     = vector.find(p)
  infix def findLast(p: A => Boolean): Option[A] = vector.findLast(p)

  infix def collectFirst[B](pf: PartialFunction[A, B]): Option[B] = vector.collectFirst(pf)

  infix def foreach[U](f: A => U): Unit                                   = vector.foreach(f)
  infix def contains[A1 >: A](elem: A1): Boolean                          = vector.contains(elem)
  infix def containsSlice[B >: A](that: scala.collection.Seq[B]): Boolean = vector.containsSlice(that)
  infix def sameElements[B >: A](o: IterableOnce[B]): Boolean             = vector.sameElements(unwrapped(o))
  infix def startsWith[B >: A](that: IterableOnce[B], offset: Int = 0): Boolean =
    vector.startsWith(unwrapped(that), offset)
  infix def endsWith[B >: A](that: Iterable[B]): Boolean = vector.endsWith(that)

  infix def corresponds[B](that: IterableOnce[B])(p: (A, B) => Boolean): Boolean =
    vector.corresponds(unwrapped(that))(p)

  infix def corresponds[B](that: scala.collection.Seq[B])(p: (A, B) => Boolean): Boolean =
    vector.corresponds(that)(p)

  infix def indexOf[B >: A](elem: B): Int                                       = vector.indexOf(elem)
  infix def indexOf[B >: A](elem: B, from: Int): Int                            = vector.indexOf(elem, from)
  infix def indexOfSlice[B >: A](that: scala.collection.Seq[B]): Int            = vector.indexOfSlice(that)
  infix def indexOfSlice[B >: A](that: scala.collection.Seq[B], from: Int): Int = vector.indexOfSlice(that, from)
  infix def indexWhere(p: A => Boolean): Int                                    = vector.indexWhere(p)
  infix def indexWhere(p: A => Boolean, from: Int): Int                         = vector.indexWhere(p, from)
  infix def lastIndexOf[B >: A](elem: B, end: Int = length - 1): Int            = vector.lastIndexOf(elem, end)
  infix def lastIndexOfSlice[B >: A](that: scala.collection.Seq[B]): Int        = vector.lastIndexOfSlice(that)

  infix def lastIndexOfSlice[B >: A](that: scala.collection.Seq[B], end: Int): Int =
    vector.lastIndexOfSlice(that, end)

  infix def lastIndexWhere(p: A => Boolean): Int           = vector.lastIndexWhere(p)
  infix def lastIndexWhere(p: A => Boolean, end: Int): Int = vector.lastIndexWhere(p, end)
  infix def segmentLength(p: A => Boolean): Int            = vector.segmentLength(p)
  infix def segmentLength(p: A => Boolean, from: Int): Int = vector.segmentLength(p, from)

  infix def search[B >: A](elem: B)(using ord: Ordering[B]): SearchResult = vector.search(elem)

  infix def search[B >: A](elem: B, from: Int, to: Int)(using ord: Ordering[B]): SearchResult =
    vector.search(elem, from, to)

  // Rendering and copying

  def mkString: String                                                = vector.mkString
  infix def mkString(sep: String): String                             = vector.mkString(sep)
  infix def mkString(start: String, sep: String, end: String): String = vector.mkString(start, sep, end)
  infix def addString(b: mutable.StringBuilder): b.type               = vector.addString(b)

  infix def addString(b: mutable.StringBuilder, sep: String): b.type =
    vector.addString(b, sep)

  infix def addString(b: mutable.StringBuilder, start: String, sep: String, end: String): b.type =
    vector.addString(b, start, sep, end)

  infix def copyToArray[B >: A](dest: Array[B]): Int             = vector.copyToArray(dest)
  infix def copyToArray[B >: A](dest: Array[B], start: Int): Int = vector.copyToArray(dest, start)

  infix def copyToArray[B >: A](xs: Array[B], start: Int, len: Int): Int =
    vector.copyToArray(xs, start, len)

  // The vector as a partial function from index to element

  infix def andThen[C](k: A => C): PartialFunction[Int, C]                = vector.andThen(k)
  infix def compose[S](g: S => Int): S => A                               = vector.compose(g)
  infix def runWith[U](action: A => U): Int => Boolean                    = vector.runWith(action)
  def elementWise: PartialFunction.ElementWiseExtractor[Int, A]           = vector.elementWise
  infix def applyOrElse[A1 <: Int, B1 >: A](x: A1, default: A1 => B1): B1 = vector.applyOrElse(x, default)

  infix def andThen[C](k: PartialFunction[A, C]): PartialFunction[Int, C] =
    vector.andThen(k)

  infix def compose[R](k: PartialFunction[R, Int]): PartialFunction[R, A] =
    vector.compose(k)

  infix def orElse[A1 <: Int, B1 >: A](that: PartialFunction[A1, B1]): PartialFunction[A1, B1] = vector.orElse(that)

  infix def unapply(a: Int): Option[A] = vector.unapply(a)
}

object NonEmptyVec {

  /** The vector of `element` followed by `elements`. */
  def apply[A](element: A, elements: A*): NonEmptyVec[A] =
    new NonEmptyVec(Vector.newBuilder[A].addOne(element).addAll(elements).result())

  /** `elements` as a non-empty vector, or `None` when there are none. A `Vector` is reused, not copied. */
  def parse[A](elements: IterableOnce[A]): Option[NonEmptyVec[A]] = {
    val vector = Vector.from(unwrapped(elements))
    if (vector.isEmpty) None else Some(new NonEmptyVec(vector))
  }

  /** `elements` as a non-empty vector, for a caller that has already established there is at least one. A `Vector` is
    * reused, not copied.
    *
    * @throws IllegalArgumentException
    *   when there are no elements
    */
  def unsafeFrom[A](elements: IterableOnce[A]): NonEmptyVec[A] = {
    val vector = Vector.from(unwrapped(elements))
    if (vector.isEmpty) throw new IllegalArgumentException("NonEmptyVec.unsafeFrom: no elements, at least one required")
    else new NonEmptyVec(vector)
  }

  /** `vector` as a non-empty vector, unchecked: for this library's own code, where non-emptiness is already proven. */
  private[nonempty] def assumeNonEmpty[A](vector: Vector[A]): NonEmptyVec[A] = new NonEmptyVec(vector)

  /** A `flatMap` function's result, or a `zip` or `patch` argument, as the collection the standard method takes: an
    * array or immutable array wrapped without a copy, as the standard conversion wraps it, any other collection as it
    * is. Shared by both types and their `WithFilter`s.
    */
  private[nonempty] def collectionOf[B](result: Array[? <: B] | IArray[B] | IterableOnce[B]): IterableOnce[B] =
    elementsOf(result)

  /** As [[collectionOf]], for a function or argument that may also be a string: its characters, wrapped without a
    * copy.
    */
  private[nonempty] def collectionOrString[B >: Char](
    result: String | Array[? <: B] | IArray[B] | IterableOnce[B]
  ): IterableOnce[B] = elementsOf(result)

  // Matched as `Any`, so the types above, not these patterns, say what may arrive. An `IArray` is an array at runtime,
  // but behind an opaque type that no pattern can name: a type test on it, or on a union holding it, cannot be checked.
  // The casts only restore the element type the signatures above already fixed.
  private def elementsOf[B](result: Any): IterableOnce[B] = result match {
    case elements: IterableOnce[?] => unwrapped(elements.asInstanceOf[IterableOnce[B]])
    case text: String              => new WrappedString(text).asInstanceOf[IterableOnce[B]]
    case array: Array[?]           => ArraySeq.unsafeWrapArray(array.asInstanceOf[Array[B]])
  }

  given nonEmptyVecCanEqual[A, B](using CanEqual[A, B]): CanEqual[NonEmptyVec[A], NonEmptyVec[B]] = CanEqual.derived

  // `flatten` and `transpose` depend on the element type, which a member cannot specialize on: overloads that differ
  // only in a context parameter are ambiguous. So they are extensions on the receivers they serve, found here, in the
  // companion. The class declares no member of either name, which would hide them.

  // A vector of non-empty collections keeps both levels non-empty. The inner collections may be vectors, sets or both,
  // of different element types: a set of a narrower type is a `NonEmptyIterableOnce` of the wider one, as
  // `Vector#flatten` reads any inner collection as an `IterableOnce[B]`. No row conversion: this extension is chosen by
  // the receiver, before an explicit `using` argument is read, and a conversion may empty a row. The standard
  // `flatten(using f)` is `flatMap(f)`, which takes one.
  extension [B](nested: NonEmptyVec[NonEmptyIterableOnce[B]]) {

    /** Every inner collection's elements, in order: never empty, since each inner collection has one. Takes the
      * element type, as `Vector#flatten` does.
      */
    def flatten[C >: B]: NonEmptyVec[C] = new NonEmptyVec(nested.vector.flatMap[C](_.elements))

    /** Rows to columns, as non-empty vectors whatever the rows' kind, as `Vector#transpose` gives vectors. Every row
      * must have the same size, as `Vector#transpose` requires. Takes the element type, as `Vector#transpose` does.
      */
    def transpose[C >: B]: NonEmptyVec[NonEmptyVec[C]] =
      new NonEmptyVec(nested.vector.transpose[C](using _.elements).map(new NonEmptyVec(_)))
  }

  extension [A](elements: NonEmptyVec[A]) {

    /** Every inner collection's elements, in order: may be empty, so a plain `Vector`. */
    def flatten[B](using asIterable: A => IterableOnce[B]): Vector[B] =
      elements.vector.flatMap(element => unwrapped(asIterable(element)))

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

    infix def map[B](f: A => B): Vector[B] = vector.withFilter(predicate).map(f)

    // The standard view's own `flatMap`, so the only overload that keeps the JVM name.
    infix def flatMap[B](f: A => IterableOnce[B]): Vector[B] =
      vector.withFilter(predicate).flatMap(element => unwrapped(f(element)))

    @targetName("flatMapNonEmptyIterableOnce")
    infix def flatMap[B](f: A => NonEmptyIterableOnce[B]): Vector[B] =
      vector.withFilter(predicate).flatMap(element => f(element).elements)

    @targetName("flatMapArrayOrCollection")
    infix def flatMap[B](f: A => Array[? <: B] | IArray[B] | IterableOnce[B]): Vector[B] =
      vector.withFilter(predicate).flatMap[B](element => collectionOf(f(element)))

    @targetName("flatMapStringOrCollection")
    infix def flatMap[B >: Char](f: A => String | Array[? <: B] | IArray[B] | IterableOnce[B]): Vector[B] =
      vector.withFilter(predicate).flatMap[B](element => NonEmptyVec.collectionOrString(f(element)))

    infix def foreach[U](f: A => U): Unit = vector.withFilter(predicate).foreach(f)

    infix def withFilter(q: A => Boolean): WithFilter[A] =
      new WithFilter(vector, element => predicate(element) && q(element))
  }
}
