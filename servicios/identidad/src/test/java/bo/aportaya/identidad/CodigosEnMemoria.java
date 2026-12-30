package bo.aportaya.identidad;

import bo.aportaya.identidad.dominio.OperacionAConfirmar;
import bo.aportaya.identidad.dominio.puertos.CodigosDeDesafio;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Doble DECLARADO de {@link CodigosDeDesafio} para las pruebas unitarias del canal por correo que no necesitan base: guarda en
 * un mapa del proceso lo que en produccion vive en {@code token_verificacion} (la prueba de dos replicas compartiendo la base
 * es {@code CU04DesafiosEntreReplicasTest}, contra PostgreSQL real).
 */
public final class CodigosEnMemoria implements CodigosDeDesafio {

    private record Fila(UUID id, OperacionAConfirmar operacion, String codigo, Instant expira, Instant entregadoEn) {}

    /** Los de entrar y los de confirmar van por separado, como en la base. */
    private record Lado(UUID usuarioId, boolean ingreso) {
        static Lado de(UUID usuarioId, OperacionAConfirmar operacion) {
            return new Lado(usuarioId, operacion.esIngreso());
        }
    }

    private final Map<Lado, Fila> vivos = new HashMap<>();
    /** Cuando salio el ultimo que se presento mal: ese tambien hace esperar. */
    private final Map<Lado, Instant> errados = new HashMap<>();

    @Override
    public UUID guardar(
            UUID usuarioId, OperacionAConfirmar operacion, String codigo, Instant ahora, Duration vigencia) {
        UUID id = UUID.randomUUID();
        vivos.put(Lado.de(usuarioId, operacion), new Fila(id, operacion, codigo, ahora.plus(vigencia), null));
        return id;
    }

    @Override
    public void marcarEntregado(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora) {
        vivos.computeIfPresent(
                Lado.de(usuarioId, operacion),
                (u, f) -> new Fila(f.id(), f.operacion(), f.codigo(), f.expira(), ahora));
    }

    @Override
    public void descartar(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora) {
        vivos.remove(Lado.de(usuarioId, operacion));
    }

    @Override
    public boolean entregado(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora) {
        var f = vivos.get(Lado.de(usuarioId, operacion));
        return f != null && f.operacion().equals(operacion) && f.entregadoEn() != null && ahora.isBefore(f.expira());
    }

    @Override
    public boolean consumir(UUID usuarioId, OperacionAConfirmar operacion, String presentado, Instant ahora) {
        var f = vivos.get(Lado.de(usuarioId, operacion));
        if (f == null || !f.operacion().equals(operacion) || !ahora.isBefore(f.expira())) {
            return false;
        }
        vivos.remove(Lado.de(usuarioId, operacion));
        boolean coincide = MessageDigest.isEqual(
                f.codigo().getBytes(StandardCharsets.UTF_8),
                (presentado == null ? "" : presentado).getBytes(StandardCharsets.UTF_8));
        if (!coincide && f.entregadoEn() != null) {
            errados.put(Lado.de(usuarioId, operacion), f.entregadoEn());
        }
        return coincide;
    }

    @Override
    public Optional<Instant> ultimoSinUsar(UUID usuarioId, OperacionAConfirmar operacion) {
        return Optional.ofNullable(vivos.get(Lado.de(usuarioId, operacion)))
                .map(Fila::entregadoEn)
                .or(() -> Optional.ofNullable(errados.get(Lado.de(usuarioId, operacion))));
    }
}
