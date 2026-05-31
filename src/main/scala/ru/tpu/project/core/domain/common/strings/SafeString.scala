package ru.tpu.project.core.domain.common.strings

import doobie.util.meta.Meta
import io.circe.Decoder
import io.circe.Encoder
import io.scalaland.chimney.Transformer
import sttp.tapir.Schema

import ru.tpu.project.core.domain.error.ValidationError

opaque type SafeString[Min <: Int, Max <: Int] = LimitedString[Min, Max]

object SafeString:
  // https://gist.github.com/imDaniX/8449f406
  private val profanityPatternStr = """(?i)(?:
    (?:(?:у|[нз]а|(?:хитро|не)?вз?[ыьъ]|с[ьъ]|(?:и|ра)[зс]ъ?|(?:о[тб]|п[оа]д)[ьъ]?|(?:.\B)+?[оаеи-])-?)?(?:
      [её](?:б(?!о[рй]|рач)|п[уа](?:ц|тс))|
      и[пб][ае][тцд][ьъ]
    ).*?|

    (?:(?:н[иеа]|(?:ра|и)[зс]|[зд]?[ао](?:т|дн[оа])?|с(?:м[еи])?|а[пб]ч|в[ъы]?|пр[еи])-?)?ху(?:[яйиеёю]|л+и(?!ган)).*?|

    бл(?:[эя]|еа?)(?:[дт][ьъ]?)?|

    \S*?(?:
      п(?:
        [иеё]зд|
        ид[аое]?р|
        ед(?:р(?!о)|[аое]р|ик)|
        охую
      )|
      бля(?:[дбц]|тс)|
      [ое]ху[яйиеё]|
      хуйн
    ).*?|

    (?:о[тб]?|про|на|вы)?м(?:
      анд(?:[ауеыи](?:л(?:и[сзщ])?[ауеиы])?|ой|[ао]в.*?|юк(?:ов|[ауи])?|е[нт]ь|ища)|
      уд(?:[яаиое].+?|е?н(?:[ьюия]|ей))|
      [ао]л[ао]ф[ьъ](?:[яиюе]|[еёо]й)
    )|

    елд[ауые].*?|
    ля[тд]ь|
    (?:[нз]а|по)х
    )"""
  private val profanityPattern = profanityPatternStr.stripMargin.replaceAll("\\s+", "").r

  inline private def check[Min <: Int & Singleton, Max <: Int & Singleton](
    l: LimitedString[Min, Max]
  ): Either[ValidationError, SafeString[Min, Max]] =
    profanityPattern.findFirstIn(l.value) match
      case Some(word) =>
        Left(
          ValidationError.Invalid(
            "КОД_ПЕНИС",
            f"Inappropriate phrase found: ${word}"
          )
        )
      case None => Right(l)

  inline def from[Min <: Int & Singleton, Max <: Int & Singleton](
    s: String
  ): Either[ValidationError, SafeString[Min, Max]] =
    LimitedString
      .from[Min, Max](s)
      .flatMap(check)

  inline def unsafe[Min <: Int & Singleton, Max <: Int & Singleton](
    s: String
  ): SafeString[Min, Max] =
    from[Min, Max](s) match
      case Right(v) => v
      case Left(err) => throw err

  def trust[Min <: Int & Singleton, Max <: Int & Singleton](
    s: String
  ): SafeString[Min, Max] =
    LimitedString.trust[Min, Max](s)

  extension [Min <: Int & Singleton, Max <: Int & Singleton](s: SafeString[Min, Max]) inline def value: String = s.asInstanceOf[String]

  inline given [Min <: Int & Singleton, Max <: Int & Singleton]: Encoder[SafeString[Min, Max]] =
    Encoder[String].contramap(_.value)

  inline given [Min <: Int & Singleton, Max <: Int & Singleton]: Decoder[SafeString[Min, Max]] =
    Decoder[String].emap { s =>
      from[Min, Max](s) match
        case Right(v) => Right(v)
        case Left(err) => Left(err.toString)
    }

  given [Min <: Int, Max <: Int]: Schema[SafeString[Min, Max]] = Schema.string

  inline given [Min <: Int & Singleton, Max <: Int & Singleton]: Meta[SafeString[Min, Max]] =
    Meta[String].imap(trust[Min, Max])(_.value)

  given Transformer[String, SafeString[1, 64]] = str => SafeString.trust(str)
