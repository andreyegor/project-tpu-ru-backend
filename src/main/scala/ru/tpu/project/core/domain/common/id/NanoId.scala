package ru.tpu.project.core.domain.common.id

import com.aventrix.jnanoid.jnanoid.NanoIdUtils

opaque type NanoId[Len <:Int] = String

object NanoId:
  private val alphabet = NanoIdUtils.DEFAULT_ALPHABET
  private val alphabetSet = alphabet.toSet

  def unsafe[Len <:Int](s: String)(using v: ValueOf[Len]): NanoId[Len] =
    require(isValid(s), s"Invalid NanoId: $s")
    s

  def fromString[Len <:Int](s: String)(using v: ValueOf[Len]): Option[NanoId[Len]] =
    Option.when(isValid(s))(s)

  def random[Len <:Int](using v: ValueOf[Len]): NanoId[Len] =
    NanoIdUtils.randomNanoId(
      NanoIdUtils.DEFAULT_NUMBER_GENERATOR,
      alphabet,
      v.value
    )

  private def isValid[Len <:Int](s: String)(using v: ValueOf[Len]): Boolean =
    s.length == v.value && s.forall(alphabetSet.contains)

  extension [Len<:Int](id: NanoId[Len]) def value: String = id
