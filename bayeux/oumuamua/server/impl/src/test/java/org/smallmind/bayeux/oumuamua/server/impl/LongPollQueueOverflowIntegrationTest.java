/*
 * Copyright (c) 2007 through 2026 David Berkman
 *
 * This file is part of the SmallMind Code Project.
 *
 * The SmallMind Code Project is free software, you can redistribute
 * it and/or modify it under either, at your discretion...
 *
 * 1) The terms of GNU Affero General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at
 * your option) any later version.
 *
 * ...or...
 *
 * 2) The terms of the Apache License, Version 2.0.
 *
 * The SmallMind Code Project is distributed in the hope that it will
 * be useful, but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License or Apache License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * and the Apache License along with the SmallMind Code Project. If not, see
 * <http://www.gnu.org/licenses/> or <http://www.apache.org/licenses/LICENSE-2.0>.
 *
 * Additional permission under the GNU Affero GPL version 3 section 7
 * ------------------------------------------------------------------
 * If you modify this Program, or any covered work, by linking or
 * combining it with other code, such other code is not for that reason
 * alone subject to any of the requirements of the GNU Affero GPL
 * version 3.
 */
package org.smallmind.bayeux.oumuamua.server.impl;

import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.jetty.client.ContentResponse;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.StringRequestContent;
import org.eclipse.jetty.http.HttpHeader;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * Demonstrates that the long-poll session queue is bounded by
 * {@code OumuamuaConfiguration.maxLongPollQueueSize} and that overflow drops the oldest
 * entries rather than blocking the producer. The test loads {@code oumuamua-overflow.xml}
 * (with {@code maxLongPollQueueSize=2}) and drives a long-polling subscriber with raw Bayeux
 * POSTs through {@link HttpClient}, so that the test itself decides when a
 * {@code /meta/connect} is outstanding. The subscriber handshakes, connects once and
 * subscribes; a publisher then floods the channel while the subscriber has no connect
 * outstanding, so every delivery lands in the queue; the subscriber's next connect must
 * return exactly the newest {@code maxLongPollQueueSize} messages.
 *
 * <p>The unit test {@code OumuamuaSessionTest.testLongPollOverflowDropsOldest} already
 * verifies the queue eviction logic deterministically. This integration test confirms
 * the same behavior is reachable over the wire through the long-polling transport, the
 * meta-connect handler, and the configurable {@code maxLongPollQueueSize} property.</p>
 */
@Test(groups = "integration")
public class LongPollQueueOverflowIntegrationTest extends AbstractBayeuxIntegrationTest {

  private static final String[] OVERFLOW_SPRING_RESOURCE_LOCATIONS = new String[] {
    "org/smallmind/bayeux/oumuamua/server/impl/logging.xml",
    "org/smallmind/bayeux/oumuamua/server/impl/oumuamua-grizzly.xml",
    "org/smallmind/bayeux/oumuamua/server/impl/oumuamua-overflow.xml"
  };
  private static final String OVERFLOW_CHANNEL = "/integration/overflow";
  private static final String CONTENT_TYPE = "application/json;charset=UTF-8";
  private static final String PAYLOAD_PREFIX = "flood-";
  private static final int PUBLISHED_COUNT = 20;
  // Mirrors maxLongPollQueueSize in oumuamua-overflow.xml
  private static final int MAX_LONG_POLL_QUEUE_SIZE = 2;

  private HttpClient httpClient;
  private ObjectMapper objectMapper;

  @Override
  protected String[] springResourceLocations () {

    return OVERFLOW_SPRING_RESOURCE_LOCATIONS;
  }

  @BeforeClass
  public void beforeClass ()
    throws Exception {

    super.beforeClass();

    objectMapper = new ObjectMapper();
    httpClient = new HttpClient();
    try {
      httpClient.start();
    } catch (Exception startException) {
      throw new IllegalStateException("Unable to start Jetty HttpClient", startException);
    }
  }

  @AfterClass
  public void afterClass ()
    throws Exception {

    if (httpClient != null) {
      httpClient.stop();
    }

    super.afterClass();
  }

  private JsonNode postBayeuxMessage (Map<String, Object> message)
    throws Exception {

    String body = objectMapper.writeValueAsString(List.of(message));
    ContentResponse response = httpClient.POST(serverUrl())
                                 .headers(headers -> headers.put(HttpHeader.CONTENT_TYPE, CONTENT_TYPE))
                                 .body(new StringRequestContent(CONTENT_TYPE, body))
                                 .send();

    Assert.assertEquals(response.getStatus(), 200, "Bayeux endpoint returned non-200 for body " + body + "; response: " + response.getContentAsString());

    JsonNode root = objectMapper.readTree(response.getContentAsString());

    Assert.assertTrue(root.isArray() && (root.size() >= 1), "Bayeux endpoint did not return a non-empty JSON array; body was " + response.getContentAsString());

    return root;
  }

  private String handshake ()
    throws Exception {

    JsonNode reply = postBayeuxMessage(Map.of(
      "channel", "/meta/handshake",
      "version", "1.0",
      "minimumVersion", "1.0",
      "supportedConnectionTypes", List.of("long-polling"),
      "id", "handshake")).get(0);

    Assert.assertTrue(reply.path("successful").asBoolean(), "Handshake reply was not successful: " + reply);

    String clientId = reply.path("clientId").asText();

    Assert.assertFalse(clientId.isEmpty(), "Handshake reply did not include a clientId: " + reply);

    return clientId;
  }

  private JsonNode connect (String clientId)
    throws Exception {

    JsonNode replies = postBayeuxMessage(Map.of(
      "channel", "/meta/connect",
      "clientId", clientId,
      "connectionType", "long-polling",
      "id", "connect"));

    Assert.assertEquals(replies.get(0).path("channel").asText(), "/meta/connect", "Connect reply on unexpected channel: " + replies);
    Assert.assertTrue(replies.get(0).path("successful").asBoolean(), "Connect reply was not successful: " + replies);

    return replies;
  }

  @Test
  public void floodingLongPollSessionPastMaxQueueSizeDropsMessages ()
    throws Exception {

    String subscriberId = handshake();

    // The first connect of a session is answered at once, which leaves the subscriber connected with no connect outstanding
    connect(subscriberId);

    JsonNode subscribeReply = postBayeuxMessage(Map.of(
      "channel", "/meta/subscribe",
      "clientId", subscriberId,
      "subscription", OVERFLOW_CHANNEL,
      "id", "subscribe")).get(0);

    Assert.assertTrue(subscribeReply.path("successful").asBoolean(), "Subscribe reply was not successful: " + subscribeReply);

    String publisherId = handshake();

    connect(publisherId);

    for (int index = 0; index < PUBLISHED_COUNT; index++) {

      JsonNode publishReply = postBayeuxMessage(Map.of(
        "channel", OVERFLOW_CHANNEL,
        "clientId", publisherId,
        "data", PAYLOAD_PREFIX + index,
        "id", "publish-" + index)).get(0);

      Assert.assertTrue(publishReply.path("successful").asBoolean(), "Publish reply was not successful: " + publishReply);
    }

    LinkedList<String> deliveredPayloadList = new LinkedList<>();

    for (JsonNode reply : connect(subscriberId)) {
      if (OVERFLOW_CHANNEL.equals(reply.path("channel").asText())) {
        deliveredPayloadList.add(reply.path("data").asText());
      }
    }

    LinkedList<String> expectedPayloadList = new LinkedList<>();

    for (int index = PUBLISHED_COUNT - MAX_LONG_POLL_QUEUE_SIZE; index < PUBLISHED_COUNT; index++) {
      expectedPayloadList.add(PAYLOAD_PREFIX + index);
    }

    Assert.assertEquals(deliveredPayloadList, expectedPayloadList, "Expected only the newest " + MAX_LONG_POLL_QUEUE_SIZE + " of " + PUBLISHED_COUNT + " published messages to survive the queue overflow (maxLongPollQueueSize=" + MAX_LONG_POLL_QUEUE_SIZE + ")");
  }
}
