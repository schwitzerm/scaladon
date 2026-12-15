package ca.schwitzer.scaladon.codec

import io.circe.*

import ca.schwitzer.scaladon.domain.*

trait MediaCodecs extends PrimitiveCodecs:

  // Declared before its consumers (`Status`, `ScheduledStatus`) because a given defined later in
  // this object is not visible to implicit search here.
  given Decoder[MediaType] =
    Decoder.decodeString.emap(value => MediaType.fromWire(value).toRight(s"Unknown media type '$value'"))

  given Decoder[MediaAttachment] = Decoder.instance { cursor =>
    for
      id          <- cursor.get[Id]("id")
      kind        <- cursor.get[MediaType]("type")
      url         <- cursor.get[Option[String]]("url").map(_.filter(_.nonEmpty))
      previewUrl  <- cursor.get[Option[String]]("preview_url").map(_.filter(_.nonEmpty))
      remoteUrl   <- cursor.get[Option[String]]("remote_url").map(_.filter(_.nonEmpty))
      textUrl     <- cursor.get[Option[String]]("text_url").map(_.filter(_.nonEmpty))
      description <- cursor.get[Option[String]]("description").map(_.filter(_.nonEmpty))
      blurhash    <- cursor.get[Option[String]]("blurhash").map(_.filter(_.nonEmpty))
    yield MediaAttachment(id, kind, url, previewUrl, remoteUrl, textUrl, description, blurhash)
  }
