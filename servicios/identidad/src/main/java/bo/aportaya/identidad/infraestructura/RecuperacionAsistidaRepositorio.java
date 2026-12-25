package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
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
            UUID id,
            UUID usuarioId,
            String correoNuevo,
            String hashCodigo,
            OffsetDateTime expiraEn,
            String ip,
            boolean perdioAutenticador,
            String huellaIdentificador,
            String huellaDispositivo) {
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
            OffsetDateTime esperaHasta,
            boolean perdioAutenticador,
            OffsetDateTime enVivoDesde) {
        @Override
        public String toString() {
            return "Pedido[id=" + id + ", estado=" + estado + "]";
        }
    }

    private static final String COLUMNAS =
            """
            SELECT id, usuario_id, estado, correo_nuevo, hash_codigo, codigo_expira_en, codigo_intentos::int AS intentos,
                   hash_credencial, clave_anverso, clave_reverso, clave_selfie, espera_hasta,
                   perdio_autenticador,
                   CASE WHEN en_vivo_desde IS NOT NULL THEN GREATEST(enviada_en, en_vivo_desde) END AS en_vivo
              FROM identidad.recuperacion_asistida WHERE id = ?
            """;

    /** Cuantos correos se mandaron a esa direccion en el ultimo dia: el tope es de la direccion, no de la cuenta. */
    public int pedidosDelDiaA(DSLContext dsl, String correoNuevo, OffsetDateTime ahora) {
        return dsl.fetchCount(dsl.selectOne()
                .from("identidad.recuperacion_asistida")
                .where("correo_nuevo = ? AND solicitada_en > ?::timestamptz", correoNuevo, ahora.minusDays(1)));
    }

    /** Y desde una misma direccion: quien manda pedidos por muchas cuentas no inunda la bandeja del equipo. */
    public int pedidosDelDiaDesde(DSLContext dsl, String ip, OffsetDateTime ahora) {
        return dsl.fetchCount(dsl.selectOne()
                .from("identidad.recuperacion_asistida")
                .where("ip_origen = ?::inet AND solicitada_en > ?::timestamptz", ip, ahora.minusDays(1)));
    }

    /**
     * Los pedidos por el mismo telefono o correo de la cuenta. Se cuentan por su huella y no por la cuenta: si solo se
     * contaran los que existen, el tope diria cuales existen.
     */
    public int pedidosDelDiaPor(DSLContext dsl, String huellaIdentificador, OffsetDateTime ahora) {
        return dsl.fetchCount(dsl.selectOne()
                .from("identidad.recuperacion_asistida")
                .where(
                        "huella_identificador = ? AND solicitada_en > ?::timestamptz",
                        huellaIdentificador,
                        ahora.minusDays(1)));
    }

    public int pedidosDelDiaDelAparato(DSLContext dsl, String huellaDispositivo, OffsetDateTime ahora) {
        return dsl.fetchCount(dsl.selectOne()
                .from("identidad.recuperacion_asistida")
                .where(
                        "huella_dispositivo = ? AND solicitada_en > ?::timestamptz",
                        huellaDispositivo,
                        ahora.minusDays(1)));
    }

    public boolean crear(DSLContext dsl, Nuevo nuevo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO identidad.recuperacion_asistida (id, usuario_id, estado, correo_nuevo, hash_codigo,
                        codigo_expira_en, codigo_intentos, fotos_subidas, solicitada_en, ip_origen, perdio_autenticador,
                        huella_identificador, huella_dispositivo, retenida_segundos)
                        VALUES (?, ?, 'CORREO_POR_CONFIRMAR', ?, ?, ?::timestamptz, 0, 0, ?::timestamptz, ?::inet, ?, ?, ?, 0)
                        ON CONFLICT DO NOTHING
                        """,
                        nuevo.id(),
                        nuevo.usuarioId(),
                        nuevo.correoNuevo(),
                        nuevo.hashCodigo(),
                        nuevo.expiraEn(),
                        ahora,
                        nuevo.ip(),
                        nuevo.perdioAutenticador(),
                        nuevo.huellaIdentificador(),
                        nuevo.huellaDispositivo())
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

    /**
     * Cuenta la subida ANTES de guardar el archivo, en su propia transaccion: sin sesion, el tope es lo unico que impide
     * llenar el almacen. {@code false} si no queda ninguna o el pedido ya no admite fotos.
     */
    public boolean reservarSubida(DSLContext dsl, UUID id, int tope) {
        return dsl.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET fotos_subidas = fotos_subidas + 1
                        WHERE id = ? AND estado = 'FOTOS_PENDIENTES' AND fotos_subidas < ?
                        """,
                        id,
                        tope)
                == 1;
    }

    /** La que habia para esa cara, con la fila tomada: de varias subidas a la vez, cada una da de baja la que piso. */
    public Optional<String> claveDe(DSLContext dsl, UUID id, String cara) {
        return dsl.fetchOptional(
                        """
                        SELECT clave_anverso, clave_reverso, clave_selfie FROM identidad.recuperacion_asistida
                        WHERE id = ? FOR UPDATE
                        """,
                        id)
                .map(f -> f.get("clave_" + cara.toLowerCase(java.util.Locale.ROOT), String.class));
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

    /** Si otro pedido de la misma cuenta ya paso a revision en vivo, este nace ahi: volver a empezar no lo saltea. */
    public boolean enviar(DSLContext dsl, UUID id, OffsetDateTime ahora, OffsetDateTime memoria) {
        return dsl.execute(
                        """
                        UPDATE identidad.recuperacion_asistida r SET estado = 'EN_REVISION', enviada_en = ?::timestamptz,
                        en_vivo_desde = CASE WHEN h.hay THEN ?::timestamptz END, en_vivo_heredado = h.hay
                        FROM (SELECT EXISTS (SELECT 1 FROM identidad.recuperacion_asistida o
                              JOIN identidad.recuperacion_asistida este ON este.id = ? AND este.usuario_id = o.usuario_id
                              WHERE o.id <> este.id AND o.en_vivo_desde > ?::timestamptz AND NOT o.en_vivo_heredado
                                AND o.estado <> 'COMPLETADA') AS hay) h
                        WHERE r.id = ? AND r.estado = 'FOTOS_PENDIENTES' AND clave_anverso IS NOT NULL
                          AND clave_reverso IS NOT NULL AND clave_selfie IS NOT NULL
                        """,
                        ahora,
                        ahora,
                        id,
                        memoria,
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
                f.get("espera_hasta", OffsetDateTime.class),
                f.get("perdio_autenticador", Boolean.class),
                f.get("en_vivo", OffsetDateTime.class));
    }
}
