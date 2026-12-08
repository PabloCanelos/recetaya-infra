package cl.duoc.recetaya.jwtauthorizer;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Clock;
import java.util.Date;
import javax.crypto.SecretKey;

import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.LocatorAdapter;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.MacAlgorithm;

final class JwtVerifier {

    private final JwtParser parser;
    private final Clock clock;

    JwtVerifier(JwtSecretSource source, String allowedAlgorithm, Clock clock) {
        MacAlgorithm algorithm = switch (allowedAlgorithm == null ? "" : allowedAlgorithm) {
            case "HS256" -> Jwts.SIG.HS256;
            case "HS384" -> Jwts.SIG.HS384;
            case "HS512" -> Jwts.SIG.HS512;
            default -> throw new IllegalStateException("Algoritmo JWT permitido ausente o inválido");
        };
        SecretKey key;
        try {
            key = Keys.hmacShaKeyFor(source.load().getBytes(StandardCharsets.UTF_8));
        } catch (RuntimeException exception) {
            throw new IllegalStateException("No se pudo inicializar el verificador JWT");
        }
        if (!("HmacSHA" + algorithm.getId().substring(2)).equals(key.getAlgorithm())) {
            throw new IllegalStateException("Algoritmo incompatible con el emisor");
        }
        this.parser = Jwts.parser()
                .keyLocator(new LocatorAdapter<Key>() {
                    @Override
                    protected Key locate(JwsHeader header) {
                        if (!algorithm.getId().equals(header.getAlgorithm())
                                || header.getCompressionAlgorithm() != null) {
                            throw new UnsupportedJwtException("Encabezado JWT no admitido");
                        }
                        return key;
                    }
                })
                .clock(() -> Date.from(clock.instant()))
                .build();
        this.clock = clock;
    }

    Principal verify(String token) {
        var claims = parser.parseSignedClaims(token).getPayload();
        String subject = claims.getSubject();
        String role = claims.get("rol", String.class);
        Object userId = claims.get("idUsuario");
        Date issuedAt = claims.getIssuedAt();
        Date expiry = claims.getExpiration();
        Date now = Date.from(clock.instant());

        if (subject == null || subject.isBlank() || role == null || role.isBlank()
                || !positiveInteger(userId) || issuedAt == null || expiry == null
                || issuedAt.after(now) || !expiry.after(now) || !expiry.after(issuedAt)) {
            throw new IllegalArgumentException("Claims JWT inválidos");
        }
        return new Principal(role, ((Number) userId).longValue());
    }

    record Principal(String role, long userId) {}

    private static boolean positiveInteger(Object value) {
        return (value instanceof Integer || value instanceof Long)
                && ((Number) value).longValue() > 0;
    }
}
