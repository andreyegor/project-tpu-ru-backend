package ru.tpu.project.core.domain.common.id

import com.aventrix.jnanoid.jnanoid.NanoIdUtils

opaque type NanoId = String

object NanoId:
  private val size = 10
  private val alphabet = NanoIdUtils.DEFAULT_ALPHABET
  private val alphabetSet = alphabet.toSet

  def unsafe(s: String): NanoId =
    require(isValid(s), s"Invalid NanoId: $s")
    s

  def fromString(s: String): Option[NanoId] =
    Option.when(isValid(s))(s)

  def random: NanoId =
    NanoIdUtils.randomNanoId(
      NanoIdUtils.DEFAULT_NUMBER_GENERATOR,
      alphabet,
      size
    )

  private def isValid(s: String): Boolean =
    s.length == size && s.forall(alphabetSet.contains)

  extension (id: NanoId) def value: String = id
