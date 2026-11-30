package cl.duoc.recetaya.jwtauthorizer;

import java.time.Duration;
import java.util.function.Function;

import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;

@FunctionalInterface
interface JwtSecretSource {

    String load();

    static JwtSecretSource configured(Function<String, String> environment) {
        return configured(environment, JwtSecretSource::readFromSecretsManager);
    }

    static JwtSecretSource configured(
            Function<String, String> environment,
            Function<String, String> secretsManager) {
        String source = environment.apply("JWT_SECRET_SOURCE");
        return switch (source == null ? "secrets-manager" : source) {
            case "secrets-manager" -> {
                String arn = requireValue(environment.apply("JWT_SECRET_ARN"));
                yield () -> requireValue(secretsManager.apply(arn));
            }
            case "environment" -> () -> requireValue(environment.apply("JWT_SECRET"));
            default -> throw new IllegalStateException("Fuente del secreto JWT desconocida");
        };
    }

    private static String readFromSecretsManager(String arn) {
        try (var client = SecretsManagerClient.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(5)))
                .build()) {
            return client.getSecretValue(request -> request.secretId(arn)).secretString();
        }
    }

    private static String requireValue(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Configuración del secreto JWT incompleta");
        }
        return value;
    }
}
