package com.magaran.nonempty

import scala.annotation.implicitNotFound
import scala.annotation.targetName
import scala.collection.immutable.ArraySeq
import scala.collection.immutable.HashSet
import scala.collection.immutable.ListSet
import scala.collection.immutable.WrappedString
import scala.collection.mutable
import scala.collection.Factory
import scala.collection.IterableOps.SizeCompareOps
import scala.collection.LazyZip2
import scala.collection.Stepper
import scala.collection.StepperShape
import scala.collection.View
import scala.compiletime.summonFrom
import scala.reflect.ClassTag

/** An immutable `Set` that holds at least one element.
  *
  * An opaque type over `Set` with no upper bound: it is not a `Set` or an `Iterable`, so a method that takes one of
  * those receives `.toSet`. There is no implicit conversion. Invariant, like `Set`.
  *
  * Every public `Set` method is offered as an extension method of the same name, with the most precise result type the
  * non-emptiness allows. One that provably keeps an element returns a `NonEmptySet` (`map`, `incl`, `union`, ...); one
  * that can remove every element returns a plain `Set` (`filter`, `excl`, `diff`, ...). Methods that only make sense on
  * a collection that may be empty are not offered: `isEmpty`, `nonEmpty`, `headOption`, `lastOption`, `maxOption`,
  * `minOption`, `maxByOption`, `minByOption`, `reduceOption`, `reduceLeftOption`, `reduceRightOption`. Deprecated `Set`
  * methods are not offered either.
  */
opaque type NonEmptySet[A] = Set[A]

object NonEmptySet {

  /** The set of `element` and `elements`. */
  def apply[A](element: A, elements: A*): NonEmptySet[A] =
    Set.newBuilder[A].addOne(element).addAll(elements).result()

  /** `set` as a non-empty set, or `None` when it is empty. The set itself is kept, whatever its implementation, so a
    * sorted set or one with its own notion of equality answers membership as it did. `Set` is invariant, so this
    * applies only at the set's own element type: widening it goes through the `IterableOnce` overload, which rebuilds
    * it unless it tests membership with plain equality.
    */
  def parse[A](set: Set[A]): Option[NonEmptySet[A]] = if (set.isEmpty) None else Some(set)

  /** `elements` as a non-empty set, or `None` when there are none. A standard hash set, list set or set of one to four
    * elements is kept as it is; any other collection, sorted sets and map key sets included, is rebuilt with ordinary
    * equality.
    */
  def parse[A](elements: IterableOnce[A]): Option[NonEmptySet[A]] = parse(setOf(elements))

  /** `set` as a non-empty set, for a caller that has already established it holds an element. The set itself is kept,
    * as by the `Set` overload of `parse`.
    *
    * @throws IllegalArgumentException
    *   when the set is empty
    */
  def unsafeFrom[A](set: Set[A]): NonEmptySet[A] =
    if (set.isEmpty) throw new IllegalArgumentException("NonEmptySet.unsafeFrom: no elements, at least one required")
    else set

  /** `elements` as a non-empty set, for a caller that has already established there is at least one. Built as by the
    * `IterableOnce` overload of `parse`.
    *
    * @throws IllegalArgumentException
    *   when there are no elements
    */
  def unsafeFrom[A](elements: IterableOnce[A]): NonEmptySet[A] = unsafeFrom(setOf(elements))

  /** `elements` as a set that answers membership soundly at `A`, which may be wider than the type they were collected
    * at. A set that tests membership with plain equality is sound at any wider type, so it is kept: the standard hash
    * set, list set and sets of one to four elements. Anything else is rebuilt from its iterator. Not `Set.from`: it
    * also keeps a map's key set, which tests membership with the map's own lookup, and an `IntMap`'s throws
    * `ClassCastException` on a key that is not an `Int`.
    */
  private def setOf[A](elements: IterableOnce[A]): Set[A] = elements match {
    // The element type cannot be tested at runtime, and need not be: equality answers at any type.
    case kept: (HashSet[?] | ListSet[?] | Set.Set1[?] | Set.Set2[?] | Set.Set3[?] | Set.Set4[?]) =>
      kept.asInstanceOf[Set[A]]
    case _ => Set.from(elements.iterator)
  }

  /** `set` as a non-empty set, unchecked: for this library's own code, where non-emptiness is already proven. */
  private[nonempty] def assumeNonEmpty[A](set: Set[A]): NonEmptySet[A] = set

  given nonEmptySetCanEqual[A, B](using CanEqual[A, B]): CanEqual[NonEmptySet[A], NonEmptySet[B]] = CanEqual.derived

  /** What a guard in a `for` comprehension yields: the standard `WithFilter`'s four operations, with `flatMap` also
    * taking a function to a non-empty set or vector, as `NonEmptySet#flatMap` does, so a non-empty generator can
    * follow the guard. A guard can drop every element, so every result is a plain `Set`. An array or string generator
    * works as on a `Set`: overloads of their own, since an overloaded method applies no conversion to the function's
    * result.
    */
  final class WithFilter[A] private[NonEmptySet] (set: Set[A], predicate: A => Boolean) {

    infix def map[B](function: A => B): Set[B] = set.withFilter(predicate).map(function)

    // A non-empty set's element type is invariant: `C` lets the result take a wider one, as `Set#flatMap`'s can.
    infix def flatMap[B, C >: B](function: A => NonEmptySet[B]): Set[C] = set.withFilter(predicate).flatMap(function)

    @targetName("flatMapNonEmptyVec")
    infix def flatMap[B](function: A => NonEmptyVec[B]): Set[B] =
      set.withFilter(predicate).flatMap(element => function(element).toVector)

    @targetName("flatMapIterableOnce")
    infix def flatMap[B](function: A => IterableOnce[B]): Set[B] = set.withFilter(predicate).flatMap(function)

    @targetName("flatMapArray")
    infix def flatMap[B](function: A => Array[B]): Set[B] =
      set.withFilter(predicate).flatMap(element => ArraySeq.unsafeWrapArray(function(element)))

    @targetName("flatMapString")
    infix def flatMap(function: A => String): Set[Char] =
      set.withFilter(predicate).flatMap(element => new WrappedString(function(element)))

    infix def foreach[U](function: A => U): Unit = set.withFilter(predicate).foreach(function)

    infix def withFilter(other: A => Boolean): WithFilter[A] =
      new WithFilter(set, element => predicate(element) && other(element))
  }

  /** What `NonEmptySet#flatMap` gives for a function returning `Inner`. A function to a non-empty set or a non-empty
    * vector gives a non-empty set; one to any other collection, which may be empty, gives a plain `Set`, and so does one
    * to an array or a string, which `Set#flatMap` takes as collections too. The result's element type may be wider than
    * the function's, as with `Set#flatMap`, when the call's expected type asks for it.
    *
    * A type class rather than three `flatMap` overloads: Scala chooses among overloaded extension methods by a lambda's
    * result type only when the call has an expected type, so `val pairs = for (a <- as; b <- bs) yield (a, b)` would
    * not compile. The price: `flatMap` takes two type arguments, the function's result type and its own, where
    * `Set#flatMap` takes the element type alone. A one-argument overload beside it would be chosen for every call
    * without type arguments, and fail on a function to a non-empty collection.
    */
  @implicitNotFound("NonEmptySet#flatMap needs a function returning a collection, but this one returns ${Inner}")
  sealed trait FlatMapResult[-Inner, Result] {
    private[nonempty] def flatMap[A](set: Set[A], function: A => Inner): Result
  }

  object FlatMapResult {

    // The inner set's element type is invariant, so `C` is what lets the result take a wider one. The other instances'
    // inner types are covariant, which lets their `B` widen.
    given nonEmptySet[B, C >: B]: FlatMapResult[NonEmptySet[B], NonEmptySet[C]] =
      FromNonEmptySet.asInstanceOf[FlatMapResult[NonEmptySet[B], NonEmptySet[C]]]

    given nonEmptyVec[B]: FlatMapResult[NonEmptyVec[B], NonEmptySet[B]] =
      FromNonEmptyVec.asInstanceOf[FlatMapResult[NonEmptyVec[B], NonEmptySet[B]]]

    given iterableOnce[B]: FlatMapResult[IterableOnce[B], Set[B]] =
      FromIterableOnce.asInstanceOf[FlatMapResult[IterableOnce[B], Set[B]]]

    // `Set#flatMap` takes a function to `IterableOnce`, so Scala converts an array or a string the function returns.
    // The type class sees the function's own result type, unconverted: these two wrap it as that conversion does.
    given array[B]: FlatMapResult[Array[B], Set[B]] = FromArray.asInstanceOf[FlatMapResult[Array[B], Set[B]]]

    given string: FlatMapResult[String, Set[Char]] = FromString

    // Stateless, so one shared instance each, cast to the element type as the standard library's `<:<.refl` is: no
    // allocation per call.
    private object FromNonEmptySet extends FlatMapResult[NonEmptySet[Any], NonEmptySet[Any]] {
      private[nonempty] def flatMap[A](set: Set[A], function: A => NonEmptySet[Any]): NonEmptySet[Any] =
        set.flatMap(function)
    }

    private object FromNonEmptyVec extends FlatMapResult[NonEmptyVec[Any], NonEmptySet[Any]] {
      private[nonempty] def flatMap[A](set: Set[A], function: A => NonEmptyVec[Any]): NonEmptySet[Any] =
        set.flatMap(element => function(element).toVector)
    }

    private object FromIterableOnce extends FlatMapResult[IterableOnce[Any], Set[Any]] {
      private[nonempty] def flatMap[A](set: Set[A], function: A => IterableOnce[Any]): Set[Any] =
        set.flatMap(function)
    }

    // An `Array[Any]` erases to `Object`, not `Object[]`, so the shared instance takes an `Array[Int]` too.
    private object FromArray extends FlatMapResult[Array[Any], Set[Any]] {
      private[nonempty] def flatMap[A](set: Set[A], function: A => Array[Any]): Set[Any] =
        set.flatMap(element => ArraySeq.unsafeWrapArray(function(element)))
    }

    private object FromString extends FlatMapResult[String, Set[Char]] {
      private[nonempty] def flatMap[A](set: Set[A], function: A => String): Set[Char] =
        set.flatMap(element => new WrappedString(function(element)))
    }
  }

  /** Every extension method, kept in an object of their own so that none overloads the constructor `apply`:
    * `NonEmptySet(inner)(inner)` builds the outer set and then checks membership in it, as `Set(inner)(inner)` does.
    */
  given nonEmptySetOperations: Operations.type = Operations

  object Operations {

    // A set of non-empty sets keeps both levels non-empty.
    extension [B](nested: NonEmptySet[NonEmptySet[B]]) {

      /** Every inner set's elements: never empty, since each inner set has one. Takes the element type, as
        * `Set#flatten` does, which the invariant inner sets would not otherwise let widen.
        */
      def flatten[C >: B]: NonEmptySet[C] = nested.flatten

      /** Rows to columns, in iteration order. Every inner set must have the same size, as `Set#transpose` requires. */
      def transpose: NonEmptySet[NonEmptySet[B]] = nested.transpose
    }

    // A set of non-empty vectors flattens to a non-empty set too.
    extension [B](nested: NonEmptySet[NonEmptyVec[B]]) {

      /** Every inner vector's elements, united: never empty, since each inner vector has one. Takes the element type,
        * as `Set#flatten` does.
        */
      @targetName("flattenNonEmptyVecs")
      def flatten[C >: B]: NonEmptySet[C] = nested.flatMap(_.toVector)
    }

    extension [A](set: NonEmptySet[A]) {

      // Leaving the type

      /** The elements as a plain `Set`. Decided at compile time: at the set's own element type, the very instance
        * wrapped, so a sorted set or one with its own equality stays one; at a wider element type, a set built as by
        * the `IterableOnce` overload of `NonEmptySet.parse`, which keeps it only when it tests membership with plain
        * equality, and so answers soundly for any element of the wider type.
        */
      inline def toSet[B >: A]: Set[B] = summonFrom {
        case sameType: (Set[A] =:= Set[B]) => sameType(set)
        case _                             => setOf[B](set)
      }

      /** The elements as a non-empty vector, in iteration order. */
      def toVector: NonEmptyVec[A] = NonEmptyVec.assumeNonEmpty(set.toVector)

      /** The elements as a non-empty `List`, in iteration order: read from one iterator, since `tail` would rebuild the
        * rest as a new set, which keeps no order.
        */
      def toList: ::[A] = {
        val elements = set.iterator
        ::(elements.next(), elements.toList)
      }

      def toSeq: Seq[A]                                      = set.toSeq
      def toIndexedSeq: IndexedSeq[A]                        = set.toIndexedSeq
      def toArray[B >: A: ClassTag]: Array[B]                = set.toArray[B]
      def toBuffer[B >: A]: mutable.Buffer[B]                = set.toBuffer[B]
      def toMap[K, V](using asPair: A <:< (K, V)): Map[K, V] = set.toMap
      infix def to[C](factory: Factory[A, C]): C             = set.to(factory)
      def iterator: Iterator[A]                              = set.iterator
      def view: View[A]                                      = set.view

      // `Set#lazyZip` types its source as the receiver's singleton, here a NonEmptySet, which has no `BuildFrom`:
      // `lazyZip(...).map(...)` would not compile. The source is this very Set, so widening it to one holds.
      infix def lazyZip[B](that: Iterable[B]): LazyZip2[A, B, Set[A]] =
        set.lazyZip(that).asInstanceOf[LazyZip2[A, B, Set[A]]]

      def stepper[S <: Stepper[?]](using shape: StepperShape[A, S]): S = set.stepper

      // Membership and size

      infix def apply(element: A): Boolean                       = set(element)
      infix def contains(element: A): Boolean                    = set.contains(element)
      infix def subsetOf(that: scala.collection.Set[A]): Boolean = set.subsetOf(that)
      def head: A                                                = set.head
      def last: A                                                = set.last
      def size: Int                                              = set.size
      def knownSize: Int                                         = set.knownSize
      infix def sizeCompare(otherSize: Int): Int                 = set.sizeCompare(otherSize)
      infix def sizeCompare(that: Iterable[?]): Int              = set.sizeCompare(that)
      def sizeIs: SizeCompareOps                                 = set.sizeIs

      // Adding: the set keeps at least the elements it had

      def + (element: A): NonEmptySet[A]                             = set + element
      infix def incl(element: A): NonEmptySet[A]                     = set.incl(element)
      infix def union(that: scala.collection.Set[A]): NonEmptySet[A] = set.union(that)
      def | (that: scala.collection.Set[A]): NonEmptySet[A]          = set | that

      /** The set with `suffix`'s elements added. Decided at compile time: at the set's own element type, the set's
        * own concatenation, which adds to it rather than rebuilding it and keeps a sorted set sorted, as `Set#++` does;
        * at a wider element type, a new set built from both.
        */
      inline def ++ [B >: A](suffix: IterableOnce[B]): NonEmptySet[B] = summonFrom {
        case sameType: (Set[A] =:= Set[B]) => sameType(set) ++ suffix
        case _                             => set ++ suffix
      }

      /** As `++`. */
      infix inline def concat[B >: A](suffix: IterableOnce[B]): NonEmptySet[B] = summonFrom {
        case sameType: (Set[A] =:= Set[B]) => sameType(set).concat(suffix)
        case _                             => set.concat(suffix)
      }

      // Removing: may remove every element, so a plain Set

      def - (element: A): Set[A]                                 = set - element
      infix def excl(element: A): Set[A]                         = set.excl(element)
      def -- (that: IterableOnce[A]): Set[A]                     = set -- that
      infix def removedAll(that: IterableOnce[A]): Set[A]        = set.removedAll(that)
      infix def diff(that: scala.collection.Set[A]): Set[A]      = set.diff(that)
      def &~ (that: scala.collection.Set[A]): Set[A]             = set &~ that
      infix def intersect(that: scala.collection.Set[A]): Set[A] = set.intersect(that)
      def & (that: scala.collection.Set[A]): Set[A]              = set & that

      // Transforming: one result per element keeps the set non-empty, though it may shrink

      infix def map[B](function: A => B): NonEmptySet[B] = set.map(function)

      /** Each element to a collection, united. To a non-empty set or vector, never empty: a `NonEmptySet`. To any
        * other collection, which may be empty: a plain `Set`. [[FlatMapResult]] picks the result type from the
        * function's.
        */
      infix def flatMap[Inner, Result](function: A => Inner)(
        using flatMapResult: FlatMapResult[Inner, Result]
      ): Result =
        flatMapResult.flatMap(set, function)

      def flatten[B](using toIterableOnce: A => IterableOnce[B]): Set[B] = set.flatten

      /** Rows to columns, in iteration order. Zero-width rows give no column, so the outer Set may be empty; every
        * column holds an element of each row, and there is a row, so each column is non-empty.
        */
      def transpose[B](using asIterable: A => Iterable[B]): Set[NonEmptySet[B]] = set.transpose

      infix def collect[B](partialFunction: PartialFunction[A, B]): Set[B] = set.collect(partialFunction)
      infix def tapEach[U](function: A => U): NonEmptySet[A]               = set.tapEach(function)
      def zipWithIndex: NonEmptySet[(A, Int)]                              = set.zipWithIndex

      /** Pairs up to the shorter side, which has an element too: never empty. */
      infix def zip[B](that: NonEmptySet[B]): NonEmptySet[(A, B)] = set.zip(that)

      /** Pairs up to the shorter side, which has an element too: never empty. */
      infix def zip[B](that: NonEmptyVec[B]): NonEmptySet[(A, B)] = set.zip(that.toVector)

      /** Pairs up to the shorter side, which may be empty. */
      infix def zip[B](that: IterableOnce[B]): Set[(A, B)] = set.zip(that)

      infix def zipAll[A1 >: A, B](that: Iterable[B], thisElement: A1, thatElement: B): NonEmptySet[(A1, B)] =
        set.zipAll(that, thisElement, thatElement)

      def unzip[A1, A2](using asPair: A => (A1, A2)): (NonEmptySet[A1], NonEmptySet[A2]) = set.unzip

      def unzip3[A1, A2, A3](using asTriple: A => (A1, A2, A3)): (NonEmptySet[A1], NonEmptySet[A2], NonEmptySet[A3]) =
        set.unzip3

      infix def scan[B >: A](initial: B)(operation: (B, B) => B): NonEmptySet[B] = set.scan(initial)(operation)
      infix def scanLeft[B](initial: B)(operation: (B, A) => B): NonEmptySet[B]  = set.scanLeft(initial)(operation)
      infix def scanRight[B](initial: B)(operation: (A, B) => B): NonEmptySet[B] = set.scanRight(initial)(operation)

      // Grouping: every group and window holds an element

      infix def groupBy[K](key: A => K): Map[K, NonEmptySet[A]] = set.groupBy(key)

      infix def groupMap[K, B](key: A => K)(function: A => B): Map[K, NonEmptySet[B]] = set.groupMap(key)(function)

      infix def groupMapReduce[K, B](key: A => K)(function: A => B)(reduce: (B, B) => B): Map[K, B] =
        set.groupMapReduce(key)(function)(reduce)

      infix def grouped(size: Int): Iterator[NonEmptySet[A]]            = set.grouped(size)
      infix def sliding(size: Int): Iterator[NonEmptySet[A]]            = set.sliding(size)
      infix def sliding(size: Int, step: Int): Iterator[NonEmptySet[A]] = set.sliding(size, step)

      /** The empty subset included. */
      def subsets(): Iterator[Set[A]] = set.subsets()

      /** `subsets(0)` yields the empty subset. */
      infix def subsets(size: Int): Iterator[Set[A]] = set.subsets(size)

      /** The last tail is empty. */
      def tails: Iterator[Set[A]] = set.tails

      /** The last init is empty. */
      def inits: Iterator[Set[A]] = set.inits

      // Selecting: may keep nothing, so a plain Set

      infix def filter(predicate: A => Boolean): Set[A]                                 = set.filter(predicate)
      infix def filterNot(predicate: A => Boolean): Set[A]                              = set.filterNot(predicate)
      infix def withFilter(predicate: A => Boolean): WithFilter[A]                      = new WithFilter(set, predicate)
      infix def partition(predicate: A => Boolean): (Set[A], Set[A])                    = set.partition(predicate)
      infix def partitionMap[A1, A2](function: A => Either[A1, A2]): (Set[A1], Set[A2]) = set.partitionMap(function)
      infix def span(predicate: A => Boolean): (Set[A], Set[A])                         = set.span(predicate)
      infix def splitAt(index: Int): (Set[A], Set[A])                                   = set.splitAt(index)
      infix def take(count: Int): Set[A]                                                = set.take(count)
      infix def takeRight(count: Int): Set[A]                                           = set.takeRight(count)
      infix def takeWhile(predicate: A => Boolean): Set[A]                              = set.takeWhile(predicate)
      infix def drop(count: Int): Set[A]                                                = set.drop(count)
      infix def dropRight(count: Int): Set[A]                                           = set.dropRight(count)
      infix def dropWhile(predicate: A => Boolean): Set[A]                              = set.dropWhile(predicate)
      infix def slice(from: Int, until: Int): Set[A]                                    = set.slice(from, until)
      def tail: Set[A]                                                                  = set.tail
      def init: Set[A]                                                                  = set.init

      // Folding and reducing: an element is always there, so no Option

      infix def fold[A1 >: A](initial: A1)(operation: (A1, A1) => A1): A1  = set.fold(initial)(operation)
      infix def foldLeft[B](initial: B)(operation: (B, A) => B): B         = set.foldLeft(initial)(operation)
      infix def foldRight[B](initial: B)(operation: (A, B) => B): B        = set.foldRight(initial)(operation)
      infix def reduce[B >: A](operation: (B, B) => B): B                  = set.reduce(operation)
      infix def reduceLeft[B >: A](operation: (B, A) => B): B              = set.reduceLeft(operation)
      infix def reduceRight[B >: A](operation: (A, B) => B): B             = set.reduceRight(operation)
      def max[B >: A](using ordering: Ordering[B]): A                      = set.max[B]
      def min[B >: A](using ordering: Ordering[B]): A                      = set.min[B]
      infix def maxBy[B](function: A => B)(using ordering: Ordering[B]): A = set.maxBy(function)
      infix def minBy[B](function: A => B)(using ordering: Ordering[B]): A = set.minBy(function)
      def sum[B >: A](using numeric: Numeric[B]): B                        = set.sum[B]
      def product[B >: A](using numeric: Numeric[B]): B                    = set.product[B]

      // Querying

      infix def count(predicate: A => Boolean): Int                                = set.count(predicate)
      infix def exists(predicate: A => Boolean): Boolean                           = set.exists(predicate)
      infix def forall(predicate: A => Boolean): Boolean                           = set.forall(predicate)
      infix def find(predicate: A => Boolean): Option[A]                           = set.find(predicate)
      infix def collectFirst[B](partialFunction: PartialFunction[A, B]): Option[B] = set.collectFirst(partialFunction)
      infix def foreach[U](function: A => U): Unit                                 = set.foreach(function)

      infix def corresponds[B](that: IterableOnce[B])(predicate: (A, B) => Boolean): Boolean =
        set.corresponds(that)(predicate)

      // Rendering and copying

      def mkString: String                                                      = set.mkString
      infix def mkString(separator: String): String                             = set.mkString(separator)
      infix def mkString(start: String, separator: String, end: String): String = set.mkString(start, separator, end)
      infix def addString(builder: mutable.StringBuilder): builder.type         = set.addString(builder)

      infix def addString(builder: mutable.StringBuilder, separator: String): builder.type =
        set.addString(builder, separator)

      infix def addString(builder: mutable.StringBuilder, start: String, separator: String, end: String): builder.type =
        set.addString(builder, start, separator, end)

      infix def copyToArray[B >: A](destination: Array[B]): Int             = set.copyToArray(destination)
      infix def copyToArray[B >: A](destination: Array[B], start: Int): Int = set.copyToArray(destination, start)

      infix def copyToArray[B >: A](destination: Array[B], start: Int, length: Int): Int =
        set.copyToArray(destination, start, length)

      // The set as a predicate on elements

      infix def andThen[C](function: Boolean => C): A => C = set.andThen(function)
      infix def compose[S](function: S => A): S => Boolean = set.compose(function)
    }
  }
}
