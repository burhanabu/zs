package com.officehelp.staff;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

public class MqttClientHelper {
    private static final String[] BROKERS = {
        "tcp://broker.hivemq.com:1883",
        "tcp://test.mosquitto.org:1883"
    };

    public interface Listener {
        void onConnected(String brokerUrl);
        void onCommand(String cmd);
        void onDisconnected();
    }

    private MqttClient client;
    private volatile boolean running = false;

    public void startLoop(String clientId, String cmdTopic, String presenceTopic, String presencePayload, Listener listener) {
        running = true;
        new Thread(() -> {
            int idx = 0;
            while (running) {
                String url = BROKERS[idx % BROKERS.length];
                try {
                    client = new MqttClient(url, clientId + "_" + (System.currentTimeMillis() % 10000), new MemoryPersistence());
                    MqttConnectOptions opts = new MqttConnectOptions();
                    opts.setCleanSession(true);
                    opts.setAutomaticReconnect(true);
                    opts.setConnectionTimeout(8);
                    opts.setKeepAliveInterval(25);
                    opts.setWill(presenceTopic, ("OFFLINE:" + clientId).getBytes(), 0, true);

                    client.setCallback(new MqttCallback() {
                        @Override
                        public void connectionLost(Throwable cause) {
                            if (listener != null) listener.onDisconnected();
                        }

                        @Override
                        public void messageArrived(String topic, MqttMessage message) {
                            if (listener != null && topic.equals(cmdTopic)) {
                                listener.onCommand(new String(message.getPayload()));
                            }
                        }

                        @Override
                        public void deliveryComplete(IMqttDeliveryToken token) {}
                    });

                    client.connect(opts);
                    client.subscribe(cmdTopic, 0);
                    publish(presenceTopic, presencePayload.getBytes(), true);
                    if (listener != null) listener.onConnected(url);

                    while (running && client != null && client.isConnected()) {
                        publish(presenceTopic, presencePayload.getBytes(), true);
                        Thread.sleep(4000);
                    }
                } catch (Exception ignored) {
                    idx++;
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException ie) {
                        break;
                    }
                }
            }
        }).start();
    }

    public void publish(String topic, byte[] payload, boolean retained) {
        if (client != null && client.isConnected()) {
            try {
                MqttMessage msg = new MqttMessage(payload);
                msg.setQos(0);
                msg.setRetained(retained);
                client.publish(topic, msg);
            } catch (Exception ignored) {}
        }
    }

    public void stop() {
        running = false;
        try {
            if (client != null) {
                if (client.isConnected()) client.disconnect();
                client.close();
            }
        } catch (Exception ignored) {}
    }
}
