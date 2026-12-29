package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.CuentaParaCobrar.Cuenta;
import bo.aportaya.entregas.dominio.CuentaParaCobrar.Enviados;
import bo.aportaya.entregas.dominio.CuentaParaCobrar.Momento;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Condicion 170 · que se le aviso a quien cobra cada periodo sobre su cuenta, en {@code entregas.estado_saga} (ADR-028), una
 * fila por periodo. Queda {@code COMPLETADA} con el recordatorio o cuando la entrega termina. Lo avisado vale para esa
 * persona ({@code participante}): si el turno pasa a otra, empieza de cero.
 */
@Component
public class SeguimientoDelCobroRepositorio {

    public static final String TIPO = "cuenta-de-cobro";

    /** Un periodo a mirar: quien cobra, en que moneda, hasta cuando se paga la cuota y que se le aviso. */
    public record Seguimiento(
            UUID periodoId,
            UUID grupoId,
            UUID turnoId,
            UUID participanteId,
            UUID usuarioId,
            String moneda,
            Optional<LocalDate> vence,
            boolean pozoListo,
            Enviados enviados) {}

    /** {@code false} si ese periodo ya se seguia. */
    public boolean abrir(DSLContext dsl, UUID periodoId, String moneda, LocalDate vence) {
        return dsl.execute(
                        """
                        INSERT INTO entregas.estado_saga (tipo_saga, clave_negocio, paso, estado, datos)
                        VALUES (?, ?, 0, 'INICIADA', jsonb_build_object('moneda', ?::text, 'vence', ?::text))
                        ON CONFLICT (tipo_saga, clave_negocio) DO NOTHING""",
                        TIPO,
                        periodoId.toString(),
                        moneda,
                        vence.toString())
                == 1;
    }

    /** Los pozos que ya esperaban antes de que este servicio escuchara la apertura del periodo. */
    public int abrirLosQueEsperan(DSLContext dsl) {
        return dsl.execute(
                """
                INSERT INTO entregas.estado_saga (tipo_saga, clave_negocio, paso, estado, datos)
                SELECT ?, e.periodo_id::text, 0, 'INICIADA', jsonb_build_object('moneda', e.moneda)
                  FROM entregas.entrega_fondo e JOIN entregas.fondeo_entrega f ON f.entrega_id = e.id
                 WHERE f.estado = 'FONDEADO' AND e.estado IN ('PROGRAMADA', 'LISTA_PARA_ENTREGA', 'AUTORIZADA')
                ON CONFLICT (tipo_saga, clave_negocio) DO NOTHING""",
                TIPO);
    }

    /**
     * El turno paso a otra persona despues de avisarle a la anterior: a la nueva no se le dijo nada, asi que empieza de cero,
     * tambien si ya se habia dado por terminado con el recordatorio. Sin {@code periodoId}, todos.
     */
    public int empezarDeCeroSiCambioElTitular(DSLContext dsl, Optional<UUID> periodoId) {
        String clave = periodoId.map(UUID::toString).orElse(null);
        return dsl.execute(
                """
                UPDATE entregas.estado_saga s
                   SET estado = 'INICIADA', datos = s.datos - 'participante' - 'ANTES' - 'RETENIDO' - 'RECORDATORIO'
                  FROM entregas.turno_del_grupo t
                 WHERE s.tipo_saga = ? AND (?::text IS NULL OR s.clave_negocio = ?::text)
                   AND t.periodo_id::text = s.clave_negocio
                   AND s.datos ->> 'participante' <> t.titular_participante_id::text
                   AND NOT EXISTS (SELECT 1 FROM entregas.entrega_fondo e
                                    WHERE e.periodo_id = t.periodo_id
                                      AND e.estado IN ('ENTREGADA', 'CONFIRMADA', 'ANULADA', 'REVERSADA'))""",
                TIPO,
                clave,
                clave);
    }

    /** La entrega ya termino: no queda nada que avisar. */
    public int cerrarLosTerminados(DSLContext dsl) {
        return dsl.execute(
                """
                UPDATE entregas.estado_saga s SET estado = 'COMPLETADA', actualizado_en = now()
                  FROM entregas.entrega_fondo e
                 WHERE s.tipo_saga = ? AND s.estado = 'INICIADA' AND s.clave_negocio = e.periodo_id::text
                   AND e.estado IN ('ENTREGADA', 'CONFIRMADA', 'ANULADA', 'REVERSADA')""",
                TIPO);
    }

    /**
     * Los que se pueden avisar hoy, del que hace mas que no se mira al mas reciente: vence pronto, o el pozo ya espera. Un
     * periodo vencido sin pozo completo no entra: no hay aviso que darle y le quitaria el lugar a otro. Sin el turno no se
     * sabe a quien.
     */
    public List<UUID> porMirar(DSLContext dsl, LocalDate hoy, LocalDate hasta, OffsetDateTime antesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT s.clave_negocio
                          FROM entregas.estado_saga s
                          JOIN entregas.turno_del_grupo t ON t.periodo_id::text = s.clave_negocio
                         WHERE s.tipo_saga = ? AND s.estado = 'INICIADA' AND s.actualizado_en < ?::timestamptz
                           AND t.titular_usuario_id IS NOT NULL
                           AND ((s.datos ->> 'vence')::date BETWEEN ?::date AND ?::date
                                OR EXISTS (SELECT 1 FROM entregas.entrega_fondo e
                                             JOIN entregas.fondeo_entrega f ON f.entrega_id = e.id
                                            WHERE e.periodo_id = t.periodo_id AND f.estado = 'FONDEADO'))
                         ORDER BY s.actualizado_en, s.clave_negocio LIMIT ?""",
                        TIPO,
                        antesDe,
                        hoy,
                        hasta,
                        limite)
                .map(f -> UUID.fromString(f.get(0, String.class)));
    }

    /** Con el candado de la fila: dos corridas a la vez no avisan dos veces. */
    public Optional<Seguimiento> tomar(DSLContext dsl, UUID periodoId) {
        return dsl.fetchOptional(
                        """
                        SELECT t.grupo_id, t.turno_id, t.titular_participante_id, t.titular_usuario_id,
                               s.datos ->> 'moneda' AS moneda, (s.datos ->> 'vence')::date AS vence,
                               jsonb_exists(s.datos, 'ANTES') AS antes, (s.datos ->> 'RETENIDO')::date AS retenido,
                               jsonb_exists(s.datos, 'RECORDATORIO') AS recordatorio,
                               EXISTS (SELECT 1 FROM entregas.entrega_fondo e
                                         JOIN entregas.fondeo_entrega f ON f.entrega_id = e.id
                                        WHERE e.periodo_id = t.periodo_id AND f.estado = 'FONDEADO') AS pozo_listo
                          FROM entregas.estado_saga s
                          JOIN entregas.turno_del_grupo t ON t.periodo_id::text = s.clave_negocio
                         WHERE s.tipo_saga = ? AND s.clave_negocio = ? AND s.estado = 'INICIADA'
                           AND t.titular_usuario_id IS NOT NULL
                           FOR UPDATE OF s""",
                        TIPO,
                        periodoId.toString())
                .map(f -> new Seguimiento(
                        periodoId,
                        f.get("grupo_id", UUID.class),
                        f.get("turno_id", UUID.class),
                        f.get("titular_participante_id", UUID.class),
                        f.get("titular_usuario_id", UUID.class),
                        f.get("moneda", String.class),
                        Optional.ofNullable(f.get("vence", LocalDate.class)),
                        f.get("pozo_listo", Boolean.class),
                        new Enviados(
                                f.get("antes", Boolean.class),
                                Optional.ofNullable(f.get("retenido", LocalDate.class)),
                                f.get("recordatorio", Boolean.class))));
    }

    /** Las cuentas de esa persona en esa moneda: el estado y hasta cuando esperan, nunca el numero. */
    public List<Cuenta> cuentas(DSLContext dsl, UUID usuarioId, String moneda) {
        return dsl.fetch(
                        """
                        SELECT estado_verificacion, bloqueada_hasta FROM entregas.cuenta_bancaria_beneficiario
                         WHERE usuario_id = ? AND moneda = ?""",
                        usuarioId,
                        moneda)
                .map(f -> new Cuenta(
                        f.get("estado_verificacion", String.class),
                        Optional.ofNullable(f.get("bloqueada_hasta", OffsetDateTime.class))));
    }

    /** Lo miro: que en la proxima tanda le toque a otro. */
    public void tocar(DSLContext dsl, UUID periodoId) {
        dsl.execute(
                "UPDATE entregas.estado_saga SET actualizado_en = now() WHERE tipo_saga = ? AND clave_negocio = ?",
                TIPO,
                periodoId.toString());
    }

    /** Con el recordatorio se termina: despues lo ve Tesoreria. */
    public void anotar(DSLContext dsl, UUID periodoId, UUID participanteId, Momento momento, LocalDate hoy) {
        dsl.execute(
                """
                UPDATE entregas.estado_saga
                   SET datos = datos || jsonb_build_object('participante', ?::text, ?::text, ?::text), estado = ?, actualizado_en = now()
                 WHERE tipo_saga = ? AND clave_negocio = ?""",
                participanteId.toString(),
                momento.name(),
                hoy.toString(),
                momento == Momento.RECORDATORIO ? "COMPLETADA" : "INICIADA",
                TIPO,
                periodoId.toString());
    }

    /** Pozos completos de quien ya recibio su recordatorio y sigue sin cobrar: los mira Tesoreria. */
    public int esperandoCuenta(DSLContext dsl) {
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM entregas.estado_saga s
                          JOIN entregas.entrega_fondo e ON e.periodo_id::text = s.clave_negocio
                         WHERE s.tipo_saga = ? AND jsonb_exists(s.datos, 'RECORDATORIO')
                           AND e.estado IN ('PROGRAMADA', 'LISTA_PARA_ENTREGA', 'AUTORIZADA')""",
                        TIPO)
                .get(0, Integer.class);
    }
}
