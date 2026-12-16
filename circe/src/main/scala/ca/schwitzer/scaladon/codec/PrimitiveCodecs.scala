package ca.schwitzer.scaladon.codec

import java.time.Instant
import scala.util.Try

import io.circe.*

import ca.schwitzer.scaladon.domain.*

/** The three primitive instances with both directions. Inherited by every consumer trait so implicit search finds them.
  */
trait PrimitiveCodecs:

  given Encoder[Id] = Encoder.encodeString.contramap[Id](_.value)
  given Decoder[Id] = Decoder.decodeString.map(Id.apply)

  given Encoder[Visibility] = Encoder.encodeString.contramap[Visibility](_.wire)
  given Decoder[Visibility] =
    Decoder.decodeString.emap(value => Visibility.fromWire(value).toRight(s"Unknown visibility '$value'"))

  given Encoder[Instant] = Encoder.encodeString.contramap[Instant](_.toString)
  given Decoder[Instant] = Decoder.decodeString.emap(value =>
    Try(Instant.parse(value)).toEither.left.map(e => s"Invalid timestamp '$value': ${e.getMessage}")
  )
