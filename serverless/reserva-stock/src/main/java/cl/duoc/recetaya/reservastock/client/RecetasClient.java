package cl.duoc.recetaya.reservastock.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
public class RecetasClient {

    private final HttpClient httpClient;
    private final String baseUrl;

    public RecetasClient(
            HttpClient httpClient,
            @Value("${recetas.base-url}") String baseUrl) {

        this.httpClient = httpClient;
        this.baseUrl = baseUrl;
    }

    public HttpResponse<String> buscarReceta(
            Integer idReceta)
            throws IOException, InterruptedException {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/v1/recetas/" + idReceta))
                .timeout(Duration.ofSeconds(3))
                .GET()
                .build();

        return httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );
    }

    public HttpResponse<String> actualizarEstado(
            Integer idReceta,
            String estado)
            throws IOException, InterruptedException {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/v1/recetas/"
                        + idReceta + "/estado?estado=" + estado))
                .timeout(Duration.ofSeconds(3))
                .method("PATCH", HttpRequest.BodyPublishers.noBody())
                .build();

        return httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );
    }
}