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
package org.smallmind.phalanx.wire.transport;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.Consumer;
import com.rabbitmq.client.Envelope;
import jakarta.jms.BytesMessage;
import jakarta.jms.Message;
import jakarta.jms.Queue;
import jakarta.jms.Topic;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.smallmind.nutsnbolts.scope.PerApplicationScope;
import org.smallmind.phalanx.wire.signal.ResultSignal;
import org.smallmind.phalanx.wire.signal.SignalCodec;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.MessageRouter;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.NameConfiguration;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.RabbitMQConnectionManager;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.RabbitMQMessage;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.RabbitMQRequestTransport;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.RabbitMQResponseTransport;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.RequestMessageRouter;
import org.smallmind.phalanx.wire.transport.amqp.rabbitmq.ResponseMessageRouter;
import org.smallmind.phalanx.wire.transport.jms.ConnectionManager;
import org.smallmind.phalanx.wire.transport.jms.JmsRequestTransport;
import org.smallmind.phalanx.wire.transport.jms.JmsResponseTransport;
import org.smallmind.phalanx.wire.transport.jms.RequestListener;
import org.smallmind.phalanx.wire.transport.jms.ResponseListener;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * JMS and RabbitMQ lend the transport a thread for one delivery. Observe the binding at request
 * dispatch or response decoding, then check the provider's binding after the callback returns.
 */
@Test(groups = "unit")
public class TransportDeliveryScopeTest {

  @DataProvider
  public Object[][] transportScopes () {

    return new Object[][] {{new PerApplicationScope()}, {null}};
  }

  @Test(dataProvider = "transportScopes")
  public void testJmsRequestDispatch (PerApplicationScope scope)
    throws Throwable {

    List<PerApplicationScope> seen = new ArrayList<>();
    JmsResponseTransport transport = Mockito.mock(JmsResponseTransport.class);
    Message message = Mockito.mock(Message.class);

    Mockito.doAnswer(invocation -> {
      seen.add(PerApplicationScope.getBound());

      return null;
    }).when(transport).execute(message);

    RequestListener listener = new RequestListener(transport, Mockito.mock(ConnectionManager.class), Mockito.mock(Queue.class), "group", null, scope);

    try {
      assertDeliveryScope(scope, seen, () -> listener.onMessage(message));
    } finally {
      listener.close();
    }
  }

  @Test(dataProvider = "transportScopes")
  public void testJmsResponseDecoding (PerApplicationScope scope)
    throws Exception {

    List<PerApplicationScope> seen = new ArrayList<>();
    BytesMessage message = Mockito.mock(BytesMessage.class);
    ResponseListener listener = new ResponseListener(Mockito.mock(JmsRequestTransport.class), Mockito.mock(ConnectionManager.class), Mockito.mock(Topic.class), recordingCodec(seen), "caller", 128, scope);

    try {
      assertDeliveryScope(scope, seen, () -> listener.onMessage(message));
    } finally {
      listener.close();
    }
  }

  @Test(dataProvider = "transportScopes")
  public void testRabbitMQRequestDispatch (PerApplicationScope scope)
    throws Throwable {

    List<PerApplicationScope> seen = new ArrayList<>();
    RabbitMQResponseTransport transport = Mockito.mock(RabbitMQResponseTransport.class);
    RabbitMQConnectionManager manager = Mockito.mock(RabbitMQConnectionManager.class);

    Mockito.when(transport.getState()).thenReturn(TransportState.PLAYING);
    Mockito.doAnswer(invocation -> {
      seen.add(PerApplicationScope.getBound());

      return null;
    }).when(transport).execute(Mockito.any(RabbitMQMessage.class));

    ResponseMessageRouter router = new ResponseMessageRouter(manager, new NameConfiguration(), transport, Mockito.mock(SignalCodec.class), "group", "instance", 0, 30, 1, true, null, scope);

    try {
      for (Consumer consumer : installedConsumers(manager, router, 3)) {
        assertDeliveryScope(scope, seen, () -> deliver(consumer));
      }
    } finally {
      router.close();
    }
  }

  @Test(dataProvider = "transportScopes")
  public void testRabbitMQResponseDecoding (PerApplicationScope scope)
    throws Exception {

    List<PerApplicationScope> seen = new ArrayList<>();
    RabbitMQConnectionManager manager = Mockito.mock(RabbitMQConnectionManager.class);
    RequestMessageRouter router = new RequestMessageRouter(manager, new NameConfiguration(), Mockito.mock(RabbitMQRequestTransport.class), recordingCodec(seen), "caller", 0, 30, true, null, scope);

    try {

      Consumer consumer = installedConsumers(manager, router, 1).getFirst();

      assertDeliveryScope(scope, seen, () -> deliver(consumer));
    } finally {
      router.close();
    }
  }

  private static SignalCodec recordingCodec (List<PerApplicationScope> seen)
    throws Exception {

    SignalCodec codec = Mockito.mock(SignalCodec.class);

    Mockito.when(codec.decode(Mockito.any(byte[].class), Mockito.anyInt(), Mockito.anyInt(), Mockito.eq(ResultSignal.class))).thenAnswer(invocation -> {
      seen.add(PerApplicationScope.getBound());

      return new ResultSignal();
    });

    return codec;
  }

  private static List<Consumer> installedConsumers (RabbitMQConnectionManager manager, MessageRouter router, int count)
    throws IOException {

    Connection connection = Mockito.mock(Connection.class);
    Channel channel = Mockito.mock(Channel.class);
    ArgumentCaptor<Consumer> consumers = ArgumentCaptor.forClass(Consumer.class);

    Mockito.when(manager.getConnection()).thenReturn(connection);
    Mockito.when(connection.createChannel()).thenReturn(channel, Mockito.mock(Channel.class));
    Mockito.when(channel.isOpen()).thenReturn(true);

    router.rebuild(connection, 1);
    Mockito.verify(channel, Mockito.times(count)).basicConsume(Mockito.anyString(), Mockito.eq(true), Mockito.anyString(), Mockito.eq(false), Mockito.eq(false), Mockito.isNull(), consumers.capture());

    return consumers.getAllValues();
  }

  private static void deliver (Consumer consumer)
    throws IOException {

    consumer.handleDelivery("consumer", new Envelope(1, false, "exchange", "key"), new AMQP.BasicProperties.Builder().build(), new byte[0]);
  }

  private static void assertDeliveryScope (PerApplicationScope scope, List<PerApplicationScope> seen, Delivery delivery)
    throws IOException {

    PerApplicationScope providerScope = new PerApplicationScope();

    // Delivery code catches failures, so check that each callback reached the probe even when it saw null.
    seen.clear();
    delivery.run();
    Assert.assertNull(PerApplicationScope.getBound());
    Assert.assertEquals(seen.size(), 1);
    Assert.assertSame(seen.getFirst(), scope);

    providerScope.call(() -> {
      delivery.run();
      Assert.assertSame(PerApplicationScope.getBound(), providerScope);

      return null;
    });
    Assert.assertEquals(seen.size(), 2);
    Assert.assertSame(seen.getLast(), (scope == null) ? providerScope : scope);
  }

  @FunctionalInterface
  private interface Delivery {

    void run ()
      throws IOException;
  }
}
