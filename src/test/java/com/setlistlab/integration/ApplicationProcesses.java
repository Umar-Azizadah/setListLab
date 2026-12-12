package com.setlistlab.integration;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rabbitmq.client.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Launches separate JVMs. This harness never shares application objects across them. */
final class ApplicationProcesses implements AutoCloseable {
    final ObjectMapper mapper = new ObjectMapper();
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    final Path logDirectory = Path.of(".cache","integration");
    final Connection broker;
    final Channel channel;
    final int port;
    Process rest,worker;
    ApplicationProcesses() throws Exception {
        Files.createDirectories(logDirectory);
        String vhost = System.getenv("RABBITMQ_VHOST");
        if (vhost == null || vhost.equals("/")) throw new IllegalStateException("Use an isolated RABBITMQ_VHOST, not the demo root vhost.");
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(System.getenv().getOrDefault("RABBITMQ_HOST","127.0.0.1"));
        factory.setPort(Integer.parseInt(System.getenv().getOrDefault("RABBITMQ_PORT","5672")));
        factory.setUsername(System.getenv("RABBITMQ_USERNAME")); factory.setPassword(System.getenv("RABBITMQ_PASSWORD"));
        factory.setVirtualHost(vhost); factory.setAutomaticRecoveryEnabled(false);
        broker = factory.newConnection("setlist-lab-test-harness"); channel = broker.createChannel();
        channel.queueDeclare("analysis.requests",true,false,false,Map.of("x-queue-type","classic"));
        channel.queueDeclare("analysis.events",true,false,false,Map.of("x-queue-type","classic"));
        if (channel.queueDeclarePassive("analysis.requests").getConsumerCount() > 0 || channel.queueDeclarePassive("analysis.events").getConsumerCount() > 0) {
            close(); throw new IllegalStateException("Test vhost already has running consumers.");
        }
        channel.queuePurge("analysis.requests"); channel.queuePurge("analysis.events");
        try (var socket = new ServerSocket(0,0,InetAddress.getLoopbackAddress())) { port = socket.getLocalPort(); }
    }
    void startRest() throws Exception {
        rest = launch(List.of("-jar","target/setlist-lab-0.1.0-SNAPSHOT-rest.jar","--server.port="+port),"rest.log");
        await(() -> {
            try { return rest.isAlive() && get("/").statusCode() == 200 && channel.queueDeclarePassive("analysis.events").getConsumerCount() == 1; }
            catch (Exception e) { return false; }
        },"REST startup");
    }
    void startWorker(boolean fixture) throws Exception {
        List<String> args = fixture ? List.of("-cp",System.getProperty("surefire.test.class.path",System.getProperty("java.class.path")),FixtureWorkerMain.class.getName())
                : List.of("-jar","target/setlist-lab-0.1.0-SNAPSHOT-worker.jar");
        worker = launch(args,fixture ? "fixture-worker.log" : "live-worker.log");
        await(() -> { try { return worker.isAlive() && channel.queueDeclarePassive("analysis.requests").getConsumerCount() == 1; } catch (Exception e) { return false; } },"worker startup");
    }
    private Process launch(List<String> args,String log) throws IOException {
        var command = new ArrayList<String>(); command.add(Path.of(System.getProperty("java.home"),"bin","java").toString()); command.addAll(args);
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(logDirectory.resolve(log).toFile()).start();
    }
    HttpResponse<String> get(String path) throws Exception { return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(5)).GET().build(),HttpResponse.BodyHandlers.ofString()); }
    HttpResponse<String> post(JsonNode body) throws Exception { return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/analyses")).timeout(Duration.ofSeconds(10))
            .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),HttpResponse.BodyHandlers.ofString()); }
    ObjectNode snapshot(long limit,String... titles) {
        ObjectNode snapshot = mapper.createObjectNode().put("name","Distributed fixture").put("timeLimitMs",limit);
        var entries = snapshot.putArray("entries");
        for (String title : titles) entries.addObject().put("entryId",UUID.randomUUID().toString()).put("title",title).put("artist","Fixture artist").put("locked",false);
        return snapshot;
    }
    String submit(JsonNode input) throws Exception {
        var response = post(input);
        if (response.statusCode() != 202) throw new AssertionError("Expected 202: " + response.body());
        String id = mapper.readTree(response.body()).path("reportId").asText();
        if (!response.headers().firstValue("Location").orElse("").equals("/api/reports/"+id)) throw new AssertionError("Missing Location");
        return id;
    }
    JsonNode report(String id) throws Exception { return mapper.readTree(get("/api/reports/"+id).body()); }
    JsonNode terminal(String id) throws Exception {
        await(() -> { try { return Set.of("COMPLETED","FAILED").contains(report(id).path("status").asText()); } catch (Exception e) { return false; } },"terminal report " + id);
        return report(id);
    }
    void publish(String queue,UUID id,byte[] bytes) throws Exception {
        channel.confirmSelect(); channel.basicPublish("",queue,true,new AMQP.BasicProperties.Builder().contentType("application/json").correlationId(id.toString()).deliveryMode(2).build(),bytes);
        channel.waitForConfirmsOrDie(5000);
    }
    static void await(BooleanSupplier check,String label) throws Exception {
        long deadline = System.nanoTime()+Duration.ofSeconds(30).toNanos();
        while (!check.getAsBoolean()) { if (System.nanoTime() > deadline) throw new AssertionError("Timed out: " + label + "; inspect .cache/integration logs"); Thread.sleep(100); }
    }
    void stopWorker() throws Exception { stop(worker); worker = null; }
    void stopRest() throws Exception { stop(rest); rest = null; }
    private static void stop(Process process) throws Exception {
        if (process != null && process.isAlive()) { process.destroy(); if (!process.waitFor(10,java.util.concurrent.TimeUnit.SECONDS)) { process.destroyForcibly().waitFor(); } }
    }
    @Override public void close() throws Exception {
        try { stopWorker(); } finally { try { stopRest(); } finally { broker.close(); } }
    }
}
