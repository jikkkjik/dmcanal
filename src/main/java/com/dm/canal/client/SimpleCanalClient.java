package com.dm.canal.client;

import com.dm.canal.model.CanalMessage;
import com.dm.canal.sink.CanalSink;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

public class SimpleCanalClient implements CanalClient, CanalSink {

    private final List<Subscription> subscriptions = new CopyOnWriteArrayList<>();

    @Override
    public void subscribe(String schema, String table, CanalMessageListener listener) {
        subscriptions.add(new Subscription(
                msg -> schema.equalsIgnoreCase(msg.getSchemaName())
                        && table.equalsIgnoreCase(msg.getTableName()),
                listener
        ));
    }

    @Override
    public void subscribeAll(CanalMessageListener listener) {
        subscriptions.add(new Subscription(msg -> true, listener));
    }

    @Override
    public void unsubscribe(String schema, String table) {
        subscriptions.removeIf(s ->
                s.predicate.equals((Predicate<CanalMessage>)
                        msg -> schema.equalsIgnoreCase(msg.getSchemaName())
                                && table.equalsIgnoreCase(msg.getTableName())));
    }

    @Override
    public void onEvent(CanalMessage message) {
        for (Subscription sub : subscriptions) {
            if (sub.predicate.test(message)) {
                try {
                    sub.listener.onMessage(message);
                } catch (Exception e) {
                    System.err.println("[SimpleCanalClient] Listener error: " + e.getMessage());
                }
            }
        }
    }

    private static class Subscription {
        final Predicate<CanalMessage> predicate;
        final CanalMessageListener listener;

        Subscription(Predicate<CanalMessage> predicate, CanalMessageListener listener) {
            this.predicate = predicate;
            this.listener = listener;
        }
    }
}
