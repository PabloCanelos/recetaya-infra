package cl.duoc.recetaya.jwtauthorizer;

import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import io.jsonwebtoken.JwtException;

public final class JwtAuthorizer implements RequestHandler<Map<String, Object>, Map<String, Object>> {

    private static final Pattern BEARER = Pattern.compile(
            "^Bearer ([A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+)$",
            Pattern.CASE_INSENSITIVE);
    private static final String MEDICO = "MEDICO";
    private static final String FARMACEUTICO = "FARMACEUTICO";
    private static final Set<String> AMBOS_ROLES = Set.of(MEDICO, FARMACEUTICO);
    private static final Map<String, Set<String>> RUTAS = Map.of(
            "GET /api/v1/usuarios", AMBOS_ROLES,
            "GET /api/v1/recetas", AMBOS_ROLES,
            "POST /api/v1/recetas", Set.of(MEDICO),
            "GET /api/v1/medicamentos", AMBOS_ROLES,
            "POST /api/v1/medicamentos", Set.of(FARMACEUTICO),
            "GET /api/v1/dispensaciones", Set.of(FARMACEUTICO),
            "POST /api/v1/dispensaciones", Set.of(FARMACEUTICO));
    private static final Map<String, Object> DENEGADO = Map.of("isAuthorized", false);
    private static final Map<String, Object> AUTORIZADO = Map.of("isAuthorized", true);

    private final JwtVerifier verifier;

    public JwtAuthorizer() {
        this(new JwtVerifier(JwtSecretSource.configured(System::getenv),
                System.getenv("JWT_ALLOWED_ALG"), Clock.systemUTC()));
    }

    JwtAuthorizer(JwtVerifier verifier) {
        this.verifier = verifier;
    }

    @Override
    public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
        if (event == null || !"2.0".equals(event.get("version"))
                || !"REQUEST".equals(event.get("type"))
                || !(event.get("routeKey") instanceof String routeKey)
                || !(event.get("requestContext") instanceof Map<?, ?> requestContext)
                || !(requestContext.get("http") instanceof Map<?, ?> http)
                || !(http.get("method") instanceof String method)
                || !(event.get("rawPath") instanceof String path)
                || !routeKey.equals(method + " " + path)
                || !(event.get("headers") instanceof Map<?, ?> headers)) {
            return DENEGADO;
        }

        Set<String> roles = RUTAS.get(routeKey);
        if (roles == null) {
            return DENEGADO;
        }

        String authorization = null;
        for (var header : headers.entrySet()) {
            if (header.getKey() instanceof String name && "Authorization".equalsIgnoreCase(name)) {
                if (authorization != null || !(header.getValue() instanceof String value)) {
                    return DENEGADO;
                }
                authorization = value;
            }
        }
        if (authorization == null) {
            return DENEGADO;
        }
        var bearer = BEARER.matcher(authorization);
        if (!bearer.matches()) {
            return DENEGADO;
        }

        try {
            var principal = verifier.verify(bearer.group(1));
            if (!roles.contains(principal.role())) {
                return DENEGADO;
            }
            if ("POST /api/v1/dispensaciones".equals(routeKey)) {
                return Map.of("isAuthorized", true,
                        "context", Map.of("idFarmaceutico", Long.toString(principal.userId())));
            }
            return AUTORIZADO;
        } catch (JwtException | IllegalArgumentException exception) {
            return DENEGADO;
        }
    }
}
