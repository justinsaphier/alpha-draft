package com.alphadraft.skeleton.mail;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

// A stand-in for an email provider's API on this machine, so tests never touch the network. It records
// each request and answers 201, or the next answer queued with answerNext.
public class FakeMailServer implements AutoCloseable {

    public record Request(String method, String path, String apiKey, String authorization, String body) {
    }

    private record Answer(int status, String body, long delayMillis) {
    }

    private final HttpServer server;
    private final BlockingQueue<Request> requests = new LinkedBlockingQueue<>();
    private final Queue<Answer> answers = new ArrayDeque<>();

    public FakeMailServer() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Answer answer;
            synchronized (answers) {
                answer = answers.isEmpty() ? new Answer(201, "{\"messageId\":\"1\"}", 0) : answers.remove();
            }
            requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                    exchange.getRequestHeaders().getFirst("api-key"), exchange.getRequestHeaders().getFirst("Authorization"), body));
            try {
                Thread.sleep(answer.delayMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(answer.status(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v3/smtp/email";
    }

    public void answerNext(int status, String body) {
        answerNext(status, body, 0);
    }

    public void answerNext(int status, String body, long delayMillis) {
        synchronized (answers) {
            answers.add(new Answer(status, body, delayMillis));
        }
    }

    // The next request, waiting a little for one to arrive. Null when none does.
    public Request next(long seconds) {
        try {
            return requests.poll(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    public int waiting() {
        return requests.size();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
