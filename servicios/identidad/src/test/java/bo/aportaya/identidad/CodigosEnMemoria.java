package bo.aportaya.identidad;

import bo.aportaya.identidad.dominio.puertos.CodigosDeDesafio;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Doble DECLARADO de {@link CodigosDeDesafio} para las pruebas unitarias del canal por correo que no necesitan base: guarda en
 * un mapa del proceso lo que en produccion vive en {@code token_verificacion} (la prueba de dos replicas compartiendo la base
 * es {@code CU04DesafiosEntreReplicasTest}, contra PostgreSQL real).
 */
public final class CodigosEnMemoria implements CodigosDeDesafio {

    private record Fila(UUID id, String codigo, Instant expira, boolean entregado) {}

    private final Map<UUID, Fila> vivos = new HashMap<>();

    @Override
    public UUID guardar(UUID usuarioId, String codigo, Instant ahora, Duration vigencia) {
        UUID id = UUID.randomUUID();
        vivos.put(usuarioId, new Fila(id, codigo, ahora.plus(vigencia), false));
        return id;
    }

    @Override
    public void marcarEntregado(UUID usuarioId, Instant ahora) {
        vivos.computeIfPresent(usuarioId, (u, f) -> new Fila(f.id(), f.codigo(), f.expira(), true));
    }

    @Override
    public void descartar(UUID usuarioId, Instant ahora) {
        vivos.remove(usuarioId);
    }

    @Override
    public boolean entregado(UUID usuarioId, Instant ahora) {
        var f = vivos.get(usuarioId);
        return f != null && f.entregado() && ahora.isBefore(f.expira());
    }

    @Override
    public boolean consumir(UUID usuarioId, String presentado, Instant ahora) {
        var f = vivos.remove(usuarioId);
        if (f == null || !ahora.isBefore(f.expira())) {
            return false;
        }
        return MessageDigest.isEqual(
                f.codigo().getBytes(StandardCharsets.UTF_8),
                (presentado == null ? "" : presentado).getBytes(StandardCharsets.UTF_8));
    }
}
