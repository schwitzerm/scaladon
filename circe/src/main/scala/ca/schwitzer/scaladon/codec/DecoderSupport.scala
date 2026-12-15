package ca.schwitzer.scaladon.codec

import java.time.{Instant, LocalDate, OffsetDateTime, ZoneOffset}
import scala.util.Try

import cats.syntax.traverse.*
import io.circe.*

/** Pure decode helpers shared by the codec traits. Not implicit instances: they are called explicitly, so they do not
  * belong in the type hierarchy the traits express.
  */
private[codec] object DecoderSupport:

  def flag(cursor: HCursor, field: String): Decoder.Result[Boolean] = cursor
    .get[Option[Boolean]](field)
    .map(_.getOrElse(false))

  def count(cursor: HCursor, field: String): Decoder.Result[Int] = cursor
    .get[Option[Int]](field)
    .map(_.getOrElse(0))

  /** Parses the three timestamp shapes Mastodon emits: RFC 3339 with `Z`, with a numeric offset (`+00:00` on verified
    * profile fields), and a bare date (`last_status_at`, since 3.1), which is midnight UTC. The strict
    * `Decoder[Instant]` stays as it was for every other field.
    */
  def parseTimestamp(value: String): Either[String, Instant] = Try(Instant.parse(value))
    .orElse(Try(OffsetDateTime.parse(value).toInstant))
    .orElse(Try(LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant))
    .toEither
    .left
    .map(error => s"Invalid timestamp '$value': ${error.getMessage}")

  def requiredTimestamp(cursor: HCursor, field: String): Decoder.Result[Instant] = cursor
    .get[String](field)
    .flatMap(value => parseTimestamp(value).left.map(message => DecodingFailure(message, cursor.history)))

  def optionalTimestamp(cursor: HCursor, field: String): Decoder.Result[Option[Instant]] = cursor
    .get[Option[String]](field)
    .flatMap {
      case Some(value) if value.nonEmpty =>
        parseTimestamp(value).left.map(message => DecodingFailure(message, cursor.history)).map(Some(_))
      case _ => Right(None)
    }

  def fieldDecoder[A](wrap: (String, String, Option[Instant]) => A): Decoder[A] = Decoder.instance { cursor =>
    for
      name       <- cursor.get[String]("name")
      value      <- cursor.get[String]("value")
      verifiedAt <- optionalTimestamp(cursor, "verified_at")
    yield wrap(name, value, verifiedAt)
  }

  /** Tag history counts are integers in the docs but numeric strings on real payloads. */
  val intLike: Decoder[Int] = Decoder.decodeJson.emap(json =>
    json.asNumber
      .flatMap(_.toInt)
      .orElse(json.asString.flatMap(_.toIntOption))
      .toRight("expected an integer or a numeric string")
  )

  /** The Token entity's `created_at` is a UNIX timestamp in seconds, unlike every other timestamp in the API. An RFC
    * 3339 string is also accepted so a proxy or a future server revision does not break token exchange.
    */
  val tokenCreatedAt: Decoder[Instant] = Decoder.instance { cursor =>
    cursor.value.asNumber
      .flatMap(_.toLong)
      .map(Instant.ofEpochSecond)
      .orElse(cursor.value.asString.flatMap(value => Try(Instant.parse(value)).toOption))
      .toRight(DecodingFailure("created_at must be a UNIX timestamp in seconds or an RFC 3339 string", cursor.history))
  }

  def decodeOption[A](json: Option[Json])(using Decoder[A]): Either[DecodingFailure, Option[A]] =
    json.traverse(Decoder[A].decodeJson)

  def optionalEntity[A](cursor: HCursor, field: String)(using Decoder[A]): Decoder.Result[Option[A]] =
    cursor.get[Option[Json]](field).flatMap(_.traverse(Decoder[A].decodeJson))
