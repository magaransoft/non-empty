package com.magaran.nonempty.consumer

import com.magaran.nonempty.NonEmptySet
import com.magaran.nonempty.NonEmptyVec

/** Code shaped the way an application uses the library, compiled as main code under the applications' full option set:
  * `-Wunused:all`, `-Wnonunit-statement`, `-Wvalue-discard`, `-Werror`, strict equality, explicit nulls. That it
  * compiles is the check; nothing here runs.
  */
object Usage {

  final case class User(name: String, age: Int) derives CanEqual

  def parsed(candidates: List[User]): Either[String, NonEmptyVec[User]] =
    NonEmptyVec.parse(candidates) match {
      case Some(users) => Right(users)
      case None        => Left("at least one user is required")
    }

  def names(users: NonEmptyVec[User]): NonEmptyVec[String] = for (user <- users) yield user.name

  def adults(users: NonEmptyVec[User]): Vector[User] = users.filter(_.age >= 18)

  def adultNames(users: NonEmptyVec[User]): Vector[String] = for (user <- users if user.age >= 18) yield user.name

  def oldest(users: NonEmptyVec[User]): User = users.maxBy(_.age)

  def totalAge(users: NonEmptyVec[User]): Int = users.map(_.age).sum

  def byAge(users: NonEmptyVec[User]): Map[Int, NonEmptyVec[User]] = users.groupBy(_.age)

  def youngestFirst(users: NonEmptyVec[User]): ::[User] = users.sortBy(_.age).toList

  def withGuest(users: NonEmptyVec[User]): NonEmptyVec[User] = User("guest", 0) +: users

  def distinctAges(users: NonEmptyVec[User]): NonEmptySet[Int] = users.map(_.age).toSet

  def sameUsers(left: NonEmptyVec[User], right: NonEmptyVec[User]): Boolean = left == right

  def assignments(users: NonEmptyVec[User], roles: NonEmptySet[String]): NonEmptyVec[(User, String)] = users.zip(roles)

  def everyRole(users: NonEmptyVec[User], rolesOf: User => NonEmptySet[String]): NonEmptySet[String] =
    users.toSet.flatMap(rolesOf)

  def someRoles(users: NonEmptyVec[User], rolesOf: User => List[String]): Vector[String] = users.flatMap(rolesOf)

  def withAdministrator(roles: NonEmptySet[String]): NonEmptySet[String] = roles ++ List("administrator")

  def withAnything(roles: NonEmptySet[String]): NonEmptySet[Any] = roles ++ List(42)

  def rolesAsAnything(roles: NonEmptySet[String]): Set[Any] = roles.toSet

  def rolesWidened(roles: NonEmptySet[String]): Set[Any] = roles.toSet[Any]

  def everyRoleWidened(users: NonEmptyVec[User], rolesOf: User => NonEmptySet[String]): NonEmptySet[Any] =
    users.toSet.flatMap(rolesOf)

  def agesAsValues(users: NonEmptyVec[User]): Vector[AnyVal] = users.flatMap(user => List(user.age))

  def agesExplicitly(users: NonEmptyVec[User]): Vector[AnyVal] =
    users.flatMap[AnyVal](user => List(user.age))

  def everyRoleOf(roleSets: NonEmptySet[NonEmptySet[String]]): NonEmptySet[Any] = roleSets.flatten

  def rolesAndAges(roles: NonEmptySet[String], ages: NonEmptySet[Int]): NonEmptySet[Any] =
    NonEmptySet(roles, ages).flatten

  def rolesThenAges(roles: NonEmptySet[String], ages: NonEmptySet[Int]): NonEmptyVec[Any] =
    NonEmptyVec(roles, ages).flatten

  def rolesByRank(rankedRoles: NonEmptyVec[NonEmptySet[String]]): NonEmptyVec[NonEmptyVec[String]] =
    rankedRoles.transpose

  def namesByPosition(teams: NonEmptySet[NonEmptyVec[User]]): NonEmptySet[NonEmptySet[Any]] =
    teams.transpose[Any]

  def everyRoleAndName(roles: NonEmptySet[String], names: NonEmptyVec[String]): NonEmptySet[String] =
    NonEmptySet(roles, names).flatten

  def adultRolesWidened(users: NonEmptyVec[User], rolesOf: User => NonEmptySet[String]): Set[Any] =
    for {
      user <- users.toSet if user.age >= 18
      role <- rolesOf(user)
    } yield role

  def agesTwice(users: NonEmptyVec[User]): Vector[Int] = users.flatMap(user => Array(user.age, user.age))

  def nameLetters(users: NonEmptyVec[User]): Set[Char] = users.toSet.flatMap(_.name)

  def nameLettersAsValues(users: NonEmptyVec[User]): Set[AnyVal] = users.toSet.flatMap(_.name)

  def nameLettersExplicitly(users: NonEmptyVec[User]): Vector[Char] = users.flatMap[Char](_.name)

  def agesFromArrays(users: NonEmptyVec[User]): Set[AnyVal] = users.toSet.flatMap[AnyVal](user => Array(user.age))

  def adultAges(users: NonEmptySet[User]): Set[Int] =
    users.flatMap(user => if (user.age >= 18) Array(user.age) else List.empty[Int])

  def initialsOrMarker(users: NonEmptyVec[User]): Vector[Char] =
    users.flatMap(user => if (user.name.isEmpty) List('?') else user.name.take(1))

  def adultNameLettersAsValues(users: NonEmptySet[User]): Set[AnyVal] =
    for {
      user   <- users if user.age >= 18
      letter <- user.name
    } yield letter

  def adultNameLetters(users: NonEmptyVec[User]): Vector[Char] =
    for {
      user   <- users if user.age >= 18
      letter <- user.name
    } yield letter

  def adultPairings(users: NonEmptyVec[User], partners: NonEmptyVec[User]): Vector[(String, String)] =
    for {
      user    <- users if user.age >= 18
      partner <- partners
    } yield (user.name, partner.name)

  def userRoles(users: NonEmptyVec[User], rolesOf: User => NonEmptySet[String]): NonEmptyVec[(String, String)] =
    for {
      user <- users
      role <- rolesOf(user)
    } yield (user.name, role)

  def adultRoles(users: NonEmptyVec[User], rolesOf: User => NonEmptySet[String]): Vector[String] =
    for {
      user <- users if user.age >= 18
      role <- rolesOf(user)
    } yield role

  def rolesHeld(roles: NonEmptySet[String], holders: String => NonEmptyVec[User]): NonEmptySet[Int] =
    roles flatMap holders map (_.age)

  def assignmentCount(users: NonEmptyVec[User], rolesOf: User => NonEmptySet[String]): Int = {
    val assignments = for {
      user <- users
      role <- rolesOf(user)
    } yield (user.name, role)
    assignments.length
  }

  def rolesByLevel(roles: NonEmptySet[String], levels: NonEmptySet[Int]): Set[(String, Int)] =
    for {
      role  <- roles if role.nonEmpty
      level <- levels
    } yield (role, level)

  def adultVisits(users: NonEmptyVec[User]): Vector[String] = {
    val visits = Vector.newBuilder[String]
    for (user <- users if user.age >= 18) visits += user.name
    visits.result()
  }

  def agesInfix(users: NonEmptyVec[User]): NonEmptyVec[Int] = users map (_.age)

  def youngestFirstInfix(users: NonEmptyVec[User]): NonEmptyVec[User] = users sortBy (_.age)

  def hasAdult(ages: NonEmptyVec[Int]): Boolean = ages contains 18

  def hasRole(roles: NonEmptySet[String], role: String): Boolean = roles contains role

  def allRoles(roles: NonEmptySet[String], others: Set[String]): NonEmptySet[String] = roles union others

  /** A method of the application's that takes a plain Vector receives `.toVector`. */
  def listed(names: Vector[String]): String = names.mkString(", ")

  def listedNames(users: NonEmptyVec[User]): String = listed(names(users).toVector)

  def visited(users: NonEmptyVec[User]): Vector[String] = {
    val visits = Vector.newBuilder[String]
    users.foreach(user => visits += user.name)
    visits.result()
  }

  /** Where the standard library takes an `IterableOnce`, a non-empty collection goes as it is. */
  def everyoneIn(teams: Vector[NonEmptyVec[User]]): Vector[User] = teams.flatten

  def rolesOfAll(users: Vector[User], rolesOf: User => NonEmptySet[String]): Vector[String] = users.flatMap(rolesOf)

  def withGuests(users: NonEmptyVec[User], guests: NonEmptyVec[User]): NonEmptyVec[User] = users ++ guests

  def rolesAsSet(roles: NonEmptySet[String]): Set[String] = Set.from(roles)

  /** A mixed argument (an array or a string on one branch) gives the plain result; a non-empty one, the non-empty. */
  def agesIfKnown(users: NonEmptyVec[User], known: Boolean): Vector[(User, Int)] =
    users.zip(if (known) Array(30) else List.empty[Int])

  def initials(users: NonEmptySet[User], short: Boolean): Set[(User, Char)] =
    users.zip(if (short) "ab" else List('z'))

  def withGuestFirst(users: NonEmptyVec[User], guests: NonEmptyVec[User]): NonEmptyVec[User] = users.patch(0, guests, 1)

  def maybeReplaced(users: NonEmptyVec[User], guests: Array[User], replace: Boolean): Vector[User] =
    users.patch(0, if (replace) guests else List.empty[User], 1)

  /** An immutable array goes wherever an array does, alone or on one branch, with the plain result. */
  def scoresFrom(users: NonEmptyVec[User], scores: IArray[Int]): Vector[Int] = users.flatMap(_ => scores)

  def scoresIfRanked(users: NonEmptySet[User], scores: IArray[Int], ranked: Boolean): Set[(User, Int)] =
    users.zip(if (ranked) scores else List.empty[Int])
}
