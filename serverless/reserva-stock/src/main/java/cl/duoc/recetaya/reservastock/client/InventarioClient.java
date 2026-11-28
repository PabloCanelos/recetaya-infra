package cl.duoc.recetaya.reservastock.client;

import cl.duoc.recetaya.reservastock.dto.ReservaStockRequestDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
public class InventarioClient {

    private final HttpClient httpClient;
    private final JsonMapper jsonMapper;
    private final String baseUrl;

    public InventarioClient(
            HttpClient httpClient,
            JsonMapper jsonMapper,
            @Value("${inventario.base-url}") String baseUrl) {

        this.httpClient = httpClient;
        this.jsonMapper = jsonMapper;
        this.baseUrl = baseUrl;
    }

    public HttpResponse<String> reservarMedicamento(
            ReservaStockRequestDTO solicitud)
            throws IOException, InterruptedException {

        String json = jsonMapper.writeValueAsString(solicitud);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/v1/reservas"))
                .timeout(Duration.ofSeconds(3))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        return httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );
    }

    public HttpResponse<String> buscarReservaPorReceta(
            Integer idReceta)
            throws IOException, InterruptedException {

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl
                        + "/api/v1/reservas/receta/"
                        + idReceta))
                .timeout(Duration.ofSeconds(3))
                .GET()
                .build();

        return httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );
    }
}