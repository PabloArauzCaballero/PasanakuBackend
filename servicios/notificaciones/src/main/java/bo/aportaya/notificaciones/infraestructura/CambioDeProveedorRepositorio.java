package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Actual;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Cambio;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Consumo;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Costo;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Estado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * E6 · {@code cambio_proveedor}, su efecto en {@code proveedor_mensajeria} y el consumo de segundos factores. Cada cambio
 * de estado lleva su precondición en el propio UPDATE (regla 96.3.2): de dos revisiones simultáneas gana una.
 */
@Component
public class CambioDeProveedorRepositorio {

    private static final String CAMPOS =
            """
            SELECT c.id, c.proveedor_id, p.codigo, p.nombre, c.accion, c.prioridad_anterior, c.prioridad_nueva,
                   c.motivo, c.estado, c.propuesto_por, c.propuesto_en, c.revisado_en, c.motivo_rechazo
              FROM notificaciones.cambio_proveedor c
              JOIN notificaciones.proveedor_mensajeria p ON p.id = c.proveedor_id
            """;

    public List<Actual> proveedores(DSLContext dsl) {
        return dsl.fetch(
                        """
                        SELECT id, codigo, nombre, canales_soportados, activo, prioridad
                          FROM notificaciones.proveedor_mensajeria ORDER BY prioridad, codigo LIMIT 200
                        """)
                .map(CambioDeProveedorRepositorio::actual);
    }

    /** La fila, bloqueada hasta el fin de la transacción: nadie la cambia entre que se mira y se escribe. */
    public Optional<Actual> bloquear(DSLContext dsl, UUID proveedorId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                                SELECT id, codigo, nombre, canales_soportados, activo, prioridad
                                  FROM notificaciones.proveedor_mensajeria WHERE id = ? FOR UPDATE
                                """,
                        proveedorId))
                .map(CambioDeProveedorRepositorio::actual);
    }

    /** Vacío si el proveedor ya tiene un cambio pendiente: lo decide el índice único, no un SELECT previo. */
    public Optional<UUID> proponer(
            DSLContext dsl,
            Actual p,
            Accion accion,
            Integer prioridadNueva,
            String motivo,
            UUID quien,
            OffsetDateTime ahora,
            UUID clave) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        INSERT INTO notificaciones.cambio_proveedor
                               (proveedor_id, accion, prioridad_anterior, prioridad_nueva, motivo, estado,
                                propuesto_por, propuesto_en, clave_idempotencia)
                        VALUES (?::uuid, ?, ?, ?::smallint, ?, 'PENDIENTE', ?::uuid, ?::timestamptz, ?::uuid)
                        ON CONFLICT DO NOTHING
                        RETURNING id
                        """,
                        p.id(),
                        accion.name(),
                        p.prioridad(),
                        prioridadNueva,
                        motivo,
                        quien,
                        ahora,
                        clave))
                .map(f -> f.get("id", UUID.class));
    }

    public Optional<UUID> porClave(DSLContext dsl, UUID clave) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT id FROM notificaciones.cambio_proveedor WHERE clave_idempotencia = ?::uuid", clave))
                .map(f -> f.get("id", UUID.class));
    }

    public Optional<Cambio> porId(DSLContext dsl, UUID id) {
        return Optional.ofNullable(dsl.fetchOne(CAMPOS + " WHERE c.id = ?", id))
                .map(CambioDeProveedorRepositorio::cambio);
    }

    /** Los pendientes primero y después el historial, del más reciente al más viejo. */
    public List<Cambio> ultimos(DSLContext dsl, int limite) {
        return dsl.fetch(CAMPOS + " ORDER BY (c.estado = 'PENDIENTE') DESC, c.propuesto_en DESC, c.id LIMIT ?", limite)
                .map(CambioDeProveedorRepositorio::cambio);
    }

    /** 1 si estaba PENDIENTE y lo propuso otra persona; 0 si no (no cambia nada). */
    public int resolver(
            DSLContext dsl, UUID id, Estado estado, UUID revisor, OffsetDateTime ahora, String motivoRechazo) {
        return dsl.execute(
                """
                UPDATE notificaciones.cambio_proveedor
                   SET estado = ?, revisado_por = ?::uuid, revisado_en = ?::timestamptz, motivo_rechazo = ?
                 WHERE id = ?::uuid AND estado = 'PENDIENTE' AND propuesto_por <> ?::uuid
                """,
                estado.name(),
                revisor,
                ahora,
                motivoRechazo,
                id,
                revisor);
    }

    /** 1 si el proveedor seguía como cuando se propuso; 0 si cambió entre medio y el pedido ya no aplica. */
    public int aplicar(DSLContext dsl, Cambio c) {
        return switch (c.accion()) {
            case ENCENDER, APAGAR ->
                dsl.execute(
                        "UPDATE notificaciones.proveedor_mensajeria SET activo = ? WHERE id = ?::uuid AND activo = ?",
                        c.accion() == Accion.ENCENDER,
                        c.proveedorId(),
                        c.accion() != Accion.ENCENDER);
            case PRIORIDAD ->
                dsl.execute(
                        """
                        UPDATE notificaciones.proveedor_mensajeria SET prioridad = ?::smallint
                         WHERE id = ?::uuid AND prioridad = ?::smallint
                        """,
                        c.prioridadNueva(),
                        c.proveedorId(),
                        c.prioridadAnterior());
        };
    }

    /** {@code true} si este acto consumió la evidencia; {@code false} si ya estaba usada. */
    public boolean consumirEvidencia(
            DSLContext dsl,
            UUID jti,
            UUID operadorId,
            UUID cambioId,
            String acto,
            OffsetDateTime ahora,
            OffsetDateTime venceEn) {
        return dsl.execute(
                        """
                        INSERT INTO notificaciones.evidencia_step_up_mensajeria
                               (jti, operador_id, cambio_id, acto, consumida_en, vence_en)
                        VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?::timestamptz, ?::timestamptz)
                        ON CONFLICT (jti) DO NOTHING
                        """,
                        jti,
                        operadorId,
                        cambioId,
                        acto,
                        ahora,
                        venceEn)
                == 1;
    }

    /**
     * Envíos por proveedor desde {@code desde}. El costo es solo el de los aceptados, por moneda. Sin destinatario ni
     * contenido: no se leen.
     */
    public Map<UUID, Consumo> consumo(DSLContext dsl, OffsetDateTime desde) {
        Map<UUID, Consumo> salida = new LinkedHashMap<>();
        dsl.fetch(
                        """
                        SELECT proveedor_id, moneda, count(*) AS envios,
                               count(*) FILTER (WHERE estado IN ('FALLIDO', 'RECHAZADO', 'EXPIRADO')) AS fallidos,
                               COALESCE(sum(costo) FILTER (WHERE estado IN
                                 ('ACEPTADO_POR_PROVEEDOR', 'ENVIADO', 'ENTREGADO', 'LEIDO')), 0) AS costo
                          FROM notificaciones.envio_notificacion
                         WHERE encolado_en >= ?::timestamptz
                         GROUP BY proveedor_id, moneda ORDER BY proveedor_id, moneda
                        """,
                        desde)
                .forEach(f -> salida.merge(
                        f.get("proveedor_id", UUID.class),
                        new Consumo(
                                f.get("envios", Long.class),
                                f.get("fallidos", Long.class),
                                List.of(new Costo(f.get("costo", BigDecimal.class), f.get("moneda", String.class)))),
                        CambioDeProveedorRepositorio::juntar));
        return salida;
    }

    /** Envíos que agotaron sus intentos y nadie reprocesó todavía. */
    public int enColaMuerta(DSLContext dsl) {
        return dsl.fetchOne("SELECT count(*) AS n FROM notificaciones.cola_muerta WHERE reprocesado_en IS NULL")
                .get("n", Integer.class);
    }

    private static Consumo juntar(Consumo a, Consumo b) {
        List<Costo> costos = new ArrayList<>(a.costos());
        costos.addAll(b.costos());
        return new Consumo(a.envios() + b.envios(), a.fallidos() + b.fallidos(), List.copyOf(costos));
    }

    private static Actual actual(Record f) {
        return new Actual(
                f.get("id", UUID.class),
                f.get("codigo", String.class),
                f.get("nombre", String.class),
                Arrays.stream(f.get("canales_soportados", String.class).split(","))
                        .map(String::trim)
                        .toList(),
                f.get("activo", Boolean.class),
                f.get("prioridad", Integer.class));
    }

    private static Cambio cambio(Record f) {
        return new Cambio(
                f.get("id", UUID.class),
                f.get("proveedor_id", UUID.class),
                f.get("codigo", String.class),
                f.get("nombre", String.class),
                Accion.valueOf(f.get("accion", String.class)),
                f.get("prioridad_anterior", Integer.class),
                f.get("prioridad_nueva", Integer.class),
                f.get("motivo", String.class),
                Estado.valueOf(f.get("estado", String.class)),
                f.get("propuesto_por", UUID.class),
                f.get("propuesto_en", OffsetDateTime.class),
                f.get("revisado_en", OffsetDateTime.class),
                f.get("motivo_rechazo", String.class));
    }
}
