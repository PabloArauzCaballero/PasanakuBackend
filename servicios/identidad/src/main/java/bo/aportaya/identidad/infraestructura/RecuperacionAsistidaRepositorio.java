package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * El expediente de la recuperacion con revision de identidad (CU-09 §4b, ADR-099 §7), del lado de quien lo pide. Toda
 * transicion lleva su precondicion en el {@code UPDATE}. Las firmas del equipo estan en
 * {@link FirmasDeRecuperacionRepositorio}.
 */
@Component
public class RecuperacionAsistidaRepositorio {

    /** Quien pide: {@code usuarioId} vacio si no coincide con ninguna cuenta; el recorrido es el mismo. */
    public record Nuevo(
            UUID id, UUID usuarioId, String correoNuevo, String hashCodigo, OffsetDateTime expiraEn, String ip) {
        @Override
        public String toString() {
            return "Nuevo[id=" + id + "]";
        }
    }

    /** Lo que hace falta para seguir el pedido. */
    public record Pedido(
            UUID id,
            UUID usuarioId,
            String estado,
            String correoNuevo,
            String hashCodigo,
            OffsetDateTime codigoExpiraEn,
            int codigoIntentos,
            String hashCredencial,
            Set<String> fotos,
            OffsetDateTime esperaHasta) {
        @Override
        public String toString() {
            return "Pedido[id=" + id + ", estado=" + estado + "]";
        }
    }

    private static final String COLUMNAS =
            """
            SELECT id, usuario_id, estado, correo_nuevo, hash_codigo, codigo_expira_en, codigo_intentos::int AS intentos,
                   hash_credencial, clave_anverso, clave_reverso, clave_selfie, espera_hasta
              FROM identidad.recuperacion_asistida WHERE id = ?
            """;

    /** Cuantos correos se mandaron a esa direccion en el ultimo dia: el tope es de la direccion, no de la cuenta. */
    public int pedidosDelDiaA(DSLContext dsl, String correoNuevo, OffsetDateTime ahora) {
        return dsl.fetchCount(dsl.selectOne()
                .from("identidad.recuperacion_asistida")
                .where("correo_nuevo = ? AND solicitada_en > ?::timestamptz", correoNuevo, ahora.minusDays(1)));
    }

    public boolean crear(DSLContext dsl, Nuevo nuevo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO identidad.recuperacion_asistida (id, usuario_id, estado, correo_nuevo, hash_codigo,
                        codigo_expira_en, codigo_intentos, solicitada_en, ip_origen)
                        VALUES (?, ?, 'CORREO_POR_CONFIRMAR', ?, ?, ?::timestamptz, 0, ?::timestamptz, ?::inet)
                        ON CONFLICT DO NOTHING
                        """,
                        nuevo.id(),
                        nuevo.usuarioId(),
                        nuevo.correoNuevo(),
                        nuevo.hashCodigo(),
                        nuevo.expiraEn(),
                        ahora,
                        nuevo.ip())
                == 1;
    }

    /** Con su candado: dos pedidos a la vez sobre el mismo expediente van en fila. */
    public Optional<Pedido> paraActualizar(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(COLUMNAS + " FOR UPDATE", id).map(RecuperacionAsistidaRepositorio::leer);
    }

    public Optional<Pedido> ver(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(COLUMNAS, id).map(RecuperacionAsistidaRepositorio::leer);
    }

    public void contarFallo(DSLContext dsl, UUID id) {
        dsl.execute(
                "UPDATE identidad.recuperacion_asistida SET codigo_intentos = codigo_intentos + 1 WHERE id = ?", id);
    }

    public void confirmarCorreo(DSLContext dsl, UUID id, String hashCredencial) {
        dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida SET estado = 'FOTOS_PENDIENTES', hash_credencial = ?
                WHERE id = ? AND estado IN ('CORREO_POR_CONFIRMAR','FOTOS_PENDIENTES')
                """,
                hashCredencial,
                id);
    }

    /** {@code false} si el pedido ya no admite fotos: lo que se reviso no se cambia despues. */
    public boolean anotarFoto(DSLContext dsl, UUID id, String cara, String clave) {
        String columna =
                switch (cara) {
                    case "ANVERSO" -> "clave_anverso";
                    case "REVERSO" -> "clave_reverso";
                    case "SELFIE" -> "clave_selfie";
                    default -> throw new IllegalArgumentException("cara desconocida");
                };
        return dsl.update(org.jooq.impl.DSL.table("identidad.recuperacion_asistida"))
                        .set(org.jooq.impl.DSL.field(columna, String.class), clave)
                        .where("id = ? AND estado = 'FOTOS_PENDIENTES'", id)
                        .execute()
                == 1;
    }

    public boolean enviar(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'EN_REVISION', enviada_en = ?::timestamptz
                        WHERE id = ? AND estado = 'FOTOS_PENDIENTES' AND clave_anverso IS NOT NULL
                          AND clave_reverso IS NOT NULL AND clave_selfie IS NOT NULL
                        """,
                        ahora,
                        id)
                == 1;
    }

    /** El codigo que salio al correo nuevo. Solo con las dos firmas y la espera cumplida (la base lo exige tambien). */
    public boolean ligarCodigo(DSLContext dsl, UUID id, UUID tokenId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'EMITIDA', token_id = ?, emitida_en = ?::timestamptz
                        WHERE id = ? AND estado IN ('APROBADA','EMITIDA') AND espera_hasta <= ?::timestamptz
                        """,
                        tokenId,
                        ahora,
                        id,
                        ahora)
                == 1;
    }

    /** El correo nuevo del pedido cuyo codigo es este, si sigue en pie. */
    public Optional<Pedido> delCodigo(DSLContext dsl, UUID tokenId) {
        return dsl.fetchOptional(
                        "SELECT id FROM identidad.recuperacion_asistida WHERE token_id = ? AND estado = 'EMITIDA'",
                        tokenId)
                .flatMap(fila -> paraActualizar(dsl, fila.get("id", UUID.class)));
    }

    public void completar(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida SET estado = 'COMPLETADA', completada_en = ?::timestamptz
                WHERE id = ? AND estado = 'EMITIDA'
                """,
                ahora,
                id);
    }

    /** Desde cuando podria entrar quien esta recuperando esta cuenta. Vacio si nadie. */
    public Optional<OffsetDateTime> enEspera(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT min(espera_hasta) AS hasta FROM identidad.recuperacion_asistida
                        WHERE usuario_id = ? AND estado IN ('APROBADA','EMITIDA')
                        """,
                        usuarioId)
                .map(fila -> fila.get("hasta", OffsetDateTime.class));
    }

    /** La duena dice que no fue ella: se frena todo pedido vivo y muere el codigo que hubiera salido. */
    public List<UUID> frenar(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'LA_DUENA_LO_FRENO'
                WHERE estado IN ('EMITIDO','ENVIADO') AND id IN (
                      SELECT token_id FROM identidad.recuperacion_asistida WHERE usuario_id = ? AND estado = 'EMITIDA')
                """,
                ahora,
                usuarioId);
        return dsl.fetch(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'FRENADA', frenada_en = ?::timestamptz
                        WHERE usuario_id = ? AND estado IN ('EN_REVISION','VERIFICADA','APROBADA','EMITIDA')
                        RETURNING id
                        """,
                        ahora,
                        usuarioId)
                .getValues("id", UUID.class);
    }

    /** Los que nadie siguio. Devuelve las fotos que ya no hacen falta. */
    public List<String> vencer(DSLContext dsl, OffsetDateTime antesDe) {
        return dsl
                .fetch(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'VENCIDA'
                        WHERE (estado IN ('CORREO_POR_CONFIRMAR','FOTOS_PENDIENTES') AND solicitada_en < ?::timestamptz)
                           OR (estado IN ('EN_REVISION','VERIFICADA') AND enviada_en < ?::timestamptz)
                           OR (estado IN ('APROBADA','EMITIDA') AND espera_hasta < ?::timestamptz)
                        RETURNING clave_anverso, clave_reverso, clave_selfie
                        """,
                        antesDe,
                        antesDe,
                        antesDe)
                .stream()
                .flatMap(f -> java.util.stream.Stream.of("clave_anverso", "clave_reverso", "clave_selfie")
                        .map(c -> f.get(c, String.class)))
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private static Pedido leer(Record f) {
        Set<String> fotos = new TreeSet<>();
        if (f.get("clave_anverso") != null) fotos.add("ANVERSO");
        if (f.get("clave_reverso") != null) fotos.add("REVERSO");
        if (f.get("clave_selfie") != null) fotos.add("SELFIE");
        return new Pedido(
                f.get("id", UUID.class),
                f.get("usuario_id", UUID.class),
                f.get("estado", String.class),
                f.get("correo_nuevo", String.class),
                f.get("hash_codigo", String.class),
                f.get("codigo_expira_en", OffsetDateTime.class),
                f.get("intentos", Integer.class),
                f.get("hash_credencial", String.class),
                fotos,
                f.get("espera_hasta", OffsetDateTime.class));
    }
}
