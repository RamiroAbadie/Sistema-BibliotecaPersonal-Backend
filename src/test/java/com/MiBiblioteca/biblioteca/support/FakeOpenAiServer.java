package com.MiBiblioteca.biblioteca.support;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;

/**
 * Servidor HTTP local que imita POST /v1/responses de OpenAI. Permite probar
 * el cliente real (serialización, headers, timeouts, códigos de error) sin
 * internet ni clave.
 */
public final class FakeOpenAiServer {

    private final HttpServer server;
    private final AtomicReference<String> ultimoBody = new AtomicReference<>();
    private final AtomicReference<String> ultimoAuth = new AtomicReference<>();
    private final AtomicReference<String> ultimoContentLength = new AtomicReference<>();
    private final AtomicInteger llamadas = new AtomicInteger();
    private volatile int status = 200;
    private volatile String respuesta = "{}";
    private volatile long demoraMs = 0;

    public FakeOpenAiServer() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/v1/responses", ex -> {
            llamadas.incrementAndGet();
            ultimoAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
            ultimoContentLength.set(ex.getRequestHeaders().getFirst("Content-Length"));
            ultimoBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                if (demoraMs > 0) Thread.sleep(demoraMs);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    public void responder(int status, String json) {
        this.status = status;
        this.respuesta = json;
        this.demoraMs = 0;
    }

    public void demorar(long ms) {
        this.demoraMs = ms;
    }

    /** Respuesta exitosa de Responses API (con una búsqueda web previa) cuyo output_text es {@code jsonSalida}. */
    public void responderSalida(String jsonSalida) {
        String texto;
        try {
            texto = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(jsonSalida);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        responder(200, """
                {"id":"resp_test","object":"response","status":"completed",
                 "output":[{"type":"web_search_call","id":"ws_test","status":"completed",
                             "action":{"type":"search","query":"libro"}},
                           {"type":"message","role":"assistant","content":[
                   {"type":"output_text","text":%s,"annotations":[]}]}]}
                """.formatted(texto));
    }

    public void reiniciar() {
        llamadas.set(0);
        ultimoBody.set(null);
        ultimoAuth.set(null);
        responder(200, "{}");
    }

    public int llamadas() { return llamadas.get(); }
    public String ultimoBody() { return ultimoBody.get(); }
    public String ultimoAuth() { return ultimoAuth.get(); }
    public String ultimoContentLength() { return ultimoContentLength.get(); }
}
