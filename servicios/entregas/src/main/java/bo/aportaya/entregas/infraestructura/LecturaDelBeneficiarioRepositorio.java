package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiCuenta;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiEntrega;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * B-34 (EJEC10) · {@code GET /entregas/mi-cobro}: la entrega del participante en un grupo y su cuenta destino, en
 * consultas fijas y parametrizadas. La cuenta la filtra ademas la politica de fila (titular). La lectura deja su rastro
 * en {@code comun.registro_acceso_datos} (regla 90.2.7), en la misma transaccion.
 */
@Component
public class LecturaDelBeneficiarioRepositorio {

    /**
     * La entrega mas reciente de ese participante en ese grupo (una por turno). Con {@code soloTurno}, la de ese turno o
     * ninguna: lo que se muestra junto a «en proceso» no puede ser el pago de otro turno.
     */
    public Optional<MiEntrega> miEntrega(DSLContext dsl, UUID grupoId, UUID participanteId, Optional<UUID> soloTurno) {
        return dsl.fetchOptional(
                        """
                        SELECT id, estado, turno_id, fecha_programada, fecha_entrega, monto_bolsa_bruto,
                               total_deducciones, monto_neto_a_entregar, moneda,
                               (SELECT CASE WHEN o.estado = 'RECHAZADA' THEN o.cuenta_destino_id END
                                  FROM entregas.orden_desembolso o
                                 WHERE o.entrega_id = e.id
                                 ORDER BY o.creada_en DESC, o.id DESC
                                 LIMIT 1) AS cuenta_rechazada
                          FROM entregas.entrega_fondo e
                         WHERE grupo_id = ? AND beneficiario_participante_id = ?
                           AND turno_id = COALESCE(CAST(? AS uuid), turno_id)
                         ORDER BY fecha_programada DESC, id DESC
                         LIMIT 1""",
                        grupoId,
                        participanteId,
                        soloTurno.orElse(null))
                .map(r -> new MiEntrega(
                        r.get("id", UUID.class),
                        r.get("estado", String.class),
                        r.get("turno_id", UUID.class),
                        r.get("fecha_programada", LocalDate.class),
                        r.get("fecha_entrega", OffsetDateTime.class),
                        r.get("monto_bolsa_bruto", BigDecimal.class),
                        r.get("total_deducciones", BigDecimal.class),
                        r.get("monto_neto_a_entregar", BigDecimal.class),
                        r.get("moneda", String.class).trim(),
                        r.get("cuenta_rechazada", UUID.class)));
    }

    /**
     * El turno de ese participante que ya llego y todavia no se pago: su entrega automatica sigue abierta o espera a una
     * persona, o su fecha paso sin acreditarse. No dice por que. Vacio si alguien la cerro, si falta recaudo o si el
     * turno se quedo sin dueño.
     */
    public Optional<UUID> turnoEnProceso(DSLContext dsl, UUID grupoId, UUID participanteId, LocalDate hoy) {
        return dsl.fetchOptional(
                        """
                        SELECT t.turno_id
                          FROM entregas.turno_del_grupo t
                          LEFT JOIN entregas.entrega_fondo e ON e.turno_id = t.turno_id
                          LEFT JOIN entregas.estado_saga s
                                 ON s.tipo_saga = ? AND s.clave_negocio = t.periodo_id::text
                                AND s.datos ->> 'grupoId' = t.grupo_id::text
                         WHERE t.grupo_id = ? AND t.titular_participante_id = ?
                           AND (e.id IS NULL OR (e.beneficiario_participante_id = t.titular_participante_id
                                AND e.estado IN ('PROGRAMADA', 'LISTA_PARA_ENTREGA', 'AUTORIZADA',
                                                 'EN_PROCESO_DESEMBOLSO', 'BLOQUEADA_POR_VALIDACION')))
                           AND (s.estado IN ('INICIADA', 'FALLIDA') OR e.fecha_programada < ?)
                           AND s.estado IS DISTINCT FROM 'EN_CURSO'
                           AND s.datos ->> 'retenida' IS NULL
                           AND s.datos ->> 'espera' IS DISTINCT FROM 'ENTREGA_CERRADA_POR_UNA_PERSONA'
                           AND NOT EXISTS (SELECT 1 FROM entregas.orden_desembolso o
                                            WHERE o.entrega_id = e.id
                                              AND o.estado IN ('CANCELADA', 'ANULACION_PENDIENTE'))
                         ORDER BY t.turno_id
                         LIMIT 1""",
                        SagaDeEntregaAutomaticaRepositorio.TIPO,
                        grupoId,
                        participanteId,
                        hoy)
                .map(r -> r.get("turno_id", UUID.class));
    }

    /** La cuenta destino del usuario: la principal, o la ultima verificada. Solo el enmascarado. */
    public Optional<MiCuenta> miCuenta(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT id, numero_enmascarado, entidad_financiera, estado_verificacion, moneda, bloqueada_hasta
                          FROM entregas.cuenta_bancaria_beneficiario
                         WHERE usuario_id = ?
                         ORDER BY es_principal DESC, verificada_en DESC NULLS LAST, id DESC
                         LIMIT 1""",
                        usuarioId)
                .map(r -> new MiCuenta(
                        r.get("id", UUID.class),
                        r.get("numero_enmascarado", String.class),
                        r.get("entidad_financiera", String.class),
                        r.get("estado_verificacion", String.class),
                        r.get("moneda", String.class).strip(),
                        r.get("bloqueada_hasta", OffsetDateTime.class)));
    }

    /** CORR-A H2 · quien leyo su propia cuenta de cobro desde el perfil, cuando y desde donde. Nunca el dato en si. */
    public void registrarLecturaDeCuenta(DSLContext dsl, UUID usuarioId, String ip, OffsetDateTime ahora) {
        lecturaDeCuenta(dsl, usuarioId, usuarioId, "Mi cuenta de cobro en el perfil (CORR-A H2)", ip, ahora);
    }

    /** CU-18 · que operador miro la cuenta de quien para decidirla. */
    public void registrarRevisionDeCuenta(
            DSLContext dsl, UUID operadorId, UUID titularId, String ip, OffsetDateTime ahora) {
        lecturaDeCuenta(dsl, operadorId, titularId, "Verificacion de la cuenta destino (P-25)", ip, ahora);
    }

    /** CU-28 · que operador vio la cuenta de quien al mirar o pedir un reenvio. */
    public void registrarRevisionParaReenvio(
            DSLContext dsl, UUID operadorId, UUID titularId, String ip, OffsetDateTime ahora) {
        lecturaDeCuenta(dsl, operadorId, titularId, "Cuenta destino del reenvio de una entrega (CU-28)", ip, ahora);
    }

    private static void lecturaDeCuenta(
            DSLContext dsl, UUID consultorId, UUID afectadoId, String motivo, String ip, OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultorId)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), afectadoId)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), "CUENTA_BANCARIA")
                .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                .set(DSL.field(DSL.name("justificacion"), String.class), motivo)
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }

    /** Quien leyo su propio cobro, cuando y desde donde. Nunca el dato en si. */
    public void registrarLectura(DSLContext dsl, UUID usuarioId, UUID grupoId, String ip, OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), usuarioId)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), usuarioId)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), "HISTORIAL_PAGOS")
                .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                .set(DSL.field(DSL.name("justificacion"), String.class), "Mi cobro en el grupo " + grupoId + " (B-34)")
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }
}
