package com.magaran.nonempty

import scala.quoted.*

/** A type's API, read at compile time, as one entry per method: its name, then each parameter clause's parameter types,
  * normalized so that a forwarder matches the method it forwards:
  *
  *   - a type is its constructor, aliases resolved, followed by its type arguments, each normalized the same way:
  *     `A => Boolean` is `scala.Function1[_,scala.Boolean]`, `Iterable[?]` is `scala.collection.Iterable[_]`;
  *   - a union is its members, normalized, in order: `Array[? <: B] | IterableOnce[B]` is
  *     `scala.Array[_] | scala.collection.IterableOnce[_]`;
  *   - a type parameter, a wildcard, and the [[ApiSurface.Element]] marker a standard collection is read at, are `_`;
  *   - `using` and `implicit` clauses are left out, and so is an extension method's receiver clause.
  *
  * `scan(_)(scala.Function2[_,_,_])` is `scan(initial)(operation)`; `head` takes no parameter clause; `subsets()` takes
  * an empty one. Overloads of one name and arity stay apart, `lengthCompare(scala.Int)` from
  * `lengthCompare(scala.collection.Iterable[_])`, and so do overloads that differ only in a type argument, as the
  * `flatMap` overloads for each kind of function result do.
  */
object ApiSurface {

  /** Stands for the element type when a standard collection is read: `publicMethods[Vector[ApiSurface.Element]]`. */
  sealed trait Element

  /** The public, non-deprecated methods of `T`, other than those it inherits from `Any`, `AnyRef` and `Matchable`
    * unchanged. Overrides of `equals`, `hashCode` and `toString` are listed.
    */
  inline def publicMethods[T]: Set[String] = ${ publicMethodsImpl[T] }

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
    val kept    = if (dropReceiver) clauses.drop(1) else clauses
    name + kept.map(_.mkString("(", ",", ")")).mkString
  }

  private def parameterClauses(using Quotes)(signature: quotes.reflect.TypeRepr): List[List[String]] = {
    import quotes.reflect.*
    signature match {
      case poly: PolyType => parameterClauses(poly.resType)
      case method: MethodType =>
        val rest = parameterClauses(method.resType)
        if (method.isImplicit) rest else method.paramTypes.map(normalize) :: rest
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
      case other                                 => other.typeSymbol.fullName
    }
  }
}
