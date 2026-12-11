package com.magaran.nonempty

import scala.quoted.*

/** A type's API, read at compile time, as one entry per method: its name, then each parameter clause, in order,
  * normalized so that a forwarder matches the method it forwards:
  *
  *   - a type parameter clause is one `_` per type parameter: `map[B]` is `map[_]`, `toMap[K, V]` is `toMap[_,_]`;
  *   - a term clause is its parameters' types. A type is its constructor, aliases resolved, followed by its type
  *     arguments, each normalized the same way: `A => Boolean` is `scala.Function1[_,scala.Boolean]`, `Iterable[?]`
  *     is `scala.collection.Iterable[_]`;
  *   - a union is its members, normalized, in order: `Array[? <: B] | IterableOnce[B]` is
  *     `scala.Array[_] | scala.collection.IterableOnce[_]`;
  *   - a type parameter, a wildcard, and the [[ApiSurface.Element]] marker a standard collection is read at, are `_`;
  *   - `using` and `implicit` clauses are left out, and so is an extension method's receiver clause, with the type
  *     parameters of its `extension` clause.
  *
  * `scan[_](_)(scala.Function2[_,_,_])` is `scan[B >: A](initial)(operation)`; `head` takes no parameter clause;
  * `subsets()` takes an empty one. Overloads of one name and arity stay apart, `lengthCompare(scala.Int)` from
  * `lengthCompare(scala.collection.Iterable[_])`; so do overloads that differ only in a type argument, as the `flatMap`
  * overloads for each kind of function result do, and those that differ only in their type parameters, as a `Set`'s
  * exact `concat(scala.collection.IterableOnce[_])` and widening `concat[_](scala.collection.IterableOnce[_])` do.
  */
object ApiSurface {

  /** Stands for the element type when a standard collection is read: `publicMethods[Vector[ApiSurface.Element]]`. */
  sealed trait Element

  /** The public, non-deprecated methods of `T`, other than those it inherits from `Any`, `AnyRef` and `Matchable`
    * unchanged. Overrides of `equals`, `hashCode` and `toString` are listed, and so are `inline` methods: a standard
    * one is API a forwarder must cover. This library's own `inline` members only refuse a call
    * ([[refusedMethods]]), so a reader of this library's surface subtracts them.
    */
  inline def publicMethods[T]: Set[String] = ${ publicMethodsImpl[T] }

  /** The public `inline` methods of `T`: in this library, the members that refuse a call at compile time, with what to
    * use instead, so that the extension methods of the same name a standard companion offers cannot be reached.
    */
  inline def refusedMethods[T]: Set[String] = ${ refusedMethodsImpl[T] }

  /** The names of every public method of `T`, deprecated and `inline` ones included, other than those it inherits from
    * `Any`, `AnyRef` and `Matchable`: what a call on a `T` finds as a member, before any extension method.
    */
  inline def memberNames[T]: Set[String] = ${ memberNamesImpl[T] }

  /** For every public method of `T`, deprecated and `inline` ones included, other than those it inherits from `Any`,
    * `AnyRef` and `Matchable`: its entry, as [[publicMethods]] writes it, to its term parameters' names, clause by
    * clause, as `(z)(op)`. A named argument reaches a method only under its parameter's own name; under any other, the
    * call falls through to an extension method that has it, such as a deprecated `IterableOnce` one.
    */
  inline def parameterNames[T]: Map[String, String] = ${ parameterNamesImpl[T] }

  /** The public extension methods declared in the object whose singleton type is `T`: what a consumer can call. */
  inline def extensionMethods[T]: Set[String] = ${ extensionMethodsImpl[T] }

  /** The alphanumeric extension methods of the object whose singleton type is `T` that take a parameter but are not
    * declared `infix`. The standard collections accept every such method infix (`elements contains element`), so a
    * forwarder must too: under `-Werror` an infix call to a method not declared `infix` fails to compile.
    */
  inline def notInfixExtensions[T]: Set[String] = ${ notInfixExtensionsImpl[T] }

  /** As [[notInfixExtensions]], for the methods the class `T` declares. */
  inline def notInfixMembers[T]: Set[String] = ${ notInfixMembersImpl[T] }

  private def publicMethodsImpl[T: Type](using Quotes): Expr[Set[String]] = {
    import quotes.reflect.*
    val owner           = TypeRepr.of[T]
    val deprecated      = TypeRepr.of[scala.deprecated].typeSymbol
    val inheritedOwners = Set(defn.AnyClass, defn.ObjectClass, TypeRepr.of[Matchable].typeSymbol)
    val entries = owner.typeSymbol.methodMembers
      .filter { method =>
        isPublic(method) && !inheritedOwners.contains(method.owner) && !method.isClassConstructor &&
        !method.hasAnnotation(deprecated)
      }
      .map(method => entry(method.name, owner.memberType(method), dropReceiver = false))
    Expr(entries.toSet)
  }

  private def refusedMethodsImpl[T: Type](using Quotes): Expr[Set[String]] = {
    import quotes.reflect.*
    val owner = TypeRepr.of[T]
    val entries = owner.typeSymbol.methodMembers
      .filter(method => isPublic(method) && method.flags.is(Flags.Inline))
      .map(method => entry(method.name, owner.memberType(method), dropReceiver = false))
    Expr(entries.toSet)
  }

  private def memberNamesImpl[T: Type](using Quotes): Expr[Set[String]] = {
    import quotes.reflect.*
    val inheritedOwners = Set(defn.AnyClass, defn.ObjectClass, TypeRepr.of[Matchable].typeSymbol)
    val names = TypeRepr
      .of[T]
      .typeSymbol
      .methodMembers
      .filter(method => isPublic(method) && !inheritedOwners.contains(method.owner) && !method.isClassConstructor)
      .map(_.name)
    Expr(names.toSet)
  }

  private def parameterNamesImpl[T: Type](using Quotes): Expr[Map[String, String]] = {
    import quotes.reflect.*
    val owner           = TypeRepr.of[T]
    val inheritedOwners = Set(defn.AnyClass, defn.ObjectClass, TypeRepr.of[Matchable].typeSymbol)
    val names = owner.typeSymbol.methodMembers
      .filter(method => isPublic(method) && !inheritedOwners.contains(method.owner) && !method.isClassConstructor)
      .map(method => entry(method.name, owner.memberType(method), dropReceiver = false) -> namesOf(method))
    Expr(names.toMap)
  }

  // Term clauses only. A `using` or `implicit` clause reads `(using name)` either way: a named context argument
  // (`max(using ord = ...)`) falls through on a mismatch as any other does.
  private def namesOf(using Quotes)(method: quotes.reflect.Symbol): String = {
    import quotes.reflect.*
    method.paramSymss
      .filter(clause => clause.forall(_.isTerm))
      .map { clause =>
        val contextual =
          clause.exists(parameter => parameter.flags.is(Flags.Given) || parameter.flags.is(Flags.Implicit))
        clause.map(_.name).mkString(if (contextual) "(using " else "(", ",", ")")
      }
      .mkString
  }

  private def extensionMethodsImpl[T: Type](using Quotes): Expr[Set[String]] = {
    import quotes.reflect.*
    val owner = TypeRepr.of[T]
    val entries = owner.typeSymbol.declaredMethods
      .filter(method => method.flags.is(Flags.ExtensionMethod) && isPublic(method))
      .map(method => entry(method.name, owner.memberType(method), dropReceiver = true))
    Expr(entries.toSet)
  }

  // Callable from outside the library: no access restriction, qualified or not, and nothing the compiler generated.
  private def isPublic(using Quotes)(method: quotes.reflect.Symbol): Boolean = {
    import quotes.reflect.*
    !method.flags.is(Flags.Private) && !method.flags.is(Flags.Protected) && !method.flags.is(Flags.Local) &&
    !method.flags.is(Flags.Synthetic) && !method.flags.is(Flags.Artifact) && method.privateWithin.isEmpty &&
    method.protectedWithin.isEmpty && !method.name.contains("$")
  }

  private def notInfixExtensionsImpl[T: Type](using Quotes): Expr[Set[String]] = {
    import quotes.reflect.*
    val extensions = TypeRepr.of[T].typeSymbol.declaredMethods.filter(_.flags.is(Flags.ExtensionMethod))
    Expr(extensions.filter(method => missesInfix(method, dropReceiver = true)).map(_.name).toSet)
  }

  private def notInfixMembersImpl[T: Type](using Quotes): Expr[Set[String]] = {
    import quotes.reflect.*
    val members = TypeRepr.of[T].typeSymbol.declaredMethods.filterNot(_.isClassConstructor)
    Expr(members.filter(method => missesInfix(method, dropReceiver = false)).map(_.name).toSet)
  }

  private def missesInfix(using Quotes)(method: quotes.reflect.Symbol, dropReceiver: Boolean): Boolean = {
    import quotes.reflect.*
    val termClauses = method.paramSymss.filter(clause => clause.forall(_.isTerm))
    val firstClause = (if (dropReceiver) termClauses.drop(1) else termClauses).headOption
    val takesParameter = firstClause.exists(clause =>
      clause.nonEmpty && !clause.exists(parameter =>
        parameter.flags.is(Flags.Given) || parameter.flags.is(Flags.Implicit)
      )
    )
    method.name.headOption.exists(_.isLetter) && takesParameter && !method.flags.is(Flags.Infix)
  }

  private def entry(using Quotes)(name: String, signature: quotes.reflect.TypeRepr, dropReceiver: Boolean): String = {
    val clauses = parameterClauses(signature)
    // An extension's receiver is its first term clause, after the type parameters of its `extension` clause.
    val kept =
      if (dropReceiver) {
        clauses
          .dropWhile {
            case Clause.TypeParameters(_) => true
            case Clause.TermParameters(_) => false
          }
          .drop(1)
      } else clauses
    name + kept.map(_.rendered).mkString
  }

  /** One clause of a signature: its type parameters, counted, or its term parameters' types, normalized. */
  private enum Clause {
    case TypeParameters(count: Int)
    case TermParameters(types: List[String])

    def rendered: String = this match {
      case TypeParameters(count) => List.fill(count)("_").mkString("[", ",", "]")
      case TermParameters(types) => types.mkString("(", ",", ")")
    }
  }

  private def parameterClauses(using Quotes)(signature: quotes.reflect.TypeRepr): List[Clause] = {
    import quotes.reflect.*
    signature match {
      case poly: PolyType => Clause.TypeParameters(poly.paramNames.size) :: parameterClauses(poly.resType)
      case method: MethodType =>
        val rest = parameterClauses(method.resType)
        if (method.isImplicit) rest else Clause.TermParameters(method.paramTypes.map(normalize)) :: rest
      case _ => Nil
    }
  }

  private def normalize(using Quotes)(parameterType: quotes.reflect.TypeRepr): String = {
    import quotes.reflect.*
    given CanEqual[Symbol, Symbol] = CanEqual.derived
    val element                    = TypeRepr.of[Element].typeSymbol
    parameterType.dealias match {
      case AnnotatedType(underlying, _) => normalize(underlying)
      case ByNameType(underlying)       => "=> " + normalize(underlying)
      case OrType(left, right)          => normalize(left) + " | " + normalize(right)
      case AppliedType(constructor, arguments) =>
        normalize(constructor) + arguments.map(normalize).mkString("[", ",", "]")
      case _: TypeBounds                         => "_"
      case _: ParamRef                           => "_"
      case other if other.typeSymbol.isTypeParam => "_"
      case other if other.typeSymbol == element  => "_"
      // A top-level definition, such as the opaque `IArray`, lives in its file's `$package` object: named as written.
      case other => other.typeSymbol.fullName.replaceAll("""[^.]+\$package\$\.""", "")
    }
  }
}
