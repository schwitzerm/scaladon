package ca.schwitzer.scaladon.codec

import io.circe.parser.decode
import munit.FunSuite

import ca.schwitzer.scaladon.codec.Codecs.given
import ca.schwitzer.scaladon.domain.{GroupedNotifications, NotificationGroup, UnreadCount}

class NotificationV2CodecsSuite extends FunSuite:

  private val minimalAccount: String =
    """{"id":"1","username":"alice","acct":"alice","display_name":"Alice","note":"",
      |"avatar":"https://x/a.png","header":"https://x/h.png","created_at":"2017-04-05T12:00:00.000Z"}""".stripMargin

  private val minimalStatus: String =
    s"""{"id":"9","uri":"https://x/users/alice/statuses/9","account":$minimalAccount,
       |"content":"<p>hi</p>","created_at":"2019-11-05T13:23:09.000Z","visibility":"public",
       |"reblogs_count":0,"favourites_count":0}""".stripMargin

  private val groupJson: String =
    """{
      |  "group_key": "g1",
      |  "notifications_count": 3,
      |  "type": "favourite",
      |  "most_recent_notification_id": "99",
      |  "page_min_id": "90",
      |  "page_max_id": null,
      |  "latest_page_notification_at": null,
      |  "sample_account_ids": ["1", "2"],
      |  "status_id": null,
      |  "collection": null,
      |  "fallback": null
      |}""".stripMargin

  test("a notification group decodes and collapses null optionals to None") {
    val group = decode[NotificationGroup](groupJson).toOption.get
    assertEquals(group.groupKey, "g1")
    assertEquals(group.notificationsCount, 3)
    assertEquals(group.kind, "favourite")
    assertEquals(group.mostRecentNotificationId.value, "99")
    assertEquals(group.pageMinId.map(_.value), Some("90"))
    assertEquals(group.pageMaxId, None)
    assertEquals(group.latestPageNotificationAt, None)
    assertEquals(group.sampleAccountIds.map(_.value), List("1", "2"))
    assertEquals(group.statusId, None)
    assertEquals(group.collection, None)
    assertEquals(group.fallback, None)
  }

  test("grouped notifications decode the deduplicated accounts, statuses and groups") {
    val json   = s"""{"accounts":[$minimalAccount],"statuses":[$minimalStatus],"notification_groups":[$groupJson]}"""
    val result = decode[GroupedNotifications](json).toOption.get
    assertEquals(result.accounts.map(_.id.value), List("1"))
    assertEquals(result.statuses.map(_.id.value), List("9"))
    assertEquals(result.notificationGroups.map(_.groupKey), List("g1"))
  }

  test("grouped notifications require the notification_groups array") {
    val json = s"""{"accounts":[$minimalAccount],"statuses":[$minimalStatus]}"""
    assert(decode[GroupedNotifications](json).isLeft)
  }

  test("an unread count decodes its count") {
    assertEquals(decode[UnreadCount]("""{"count":7}""").toOption.get.count, 7)
  }
