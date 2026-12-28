package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.LecturaDeRetiro;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code GET /billetera/retiros/{ordenId}} (EJEC10): la orden y su destino, en una consulta parametrizada del esquema
 * propio, bajo la politica de fila (titular o rol privilegiado). Y el rastro de esa lectura en
 * {@code comun.registro_acceso_datos} (regla 90.2.7), en la misma transaccion: si no se puede escribir, no se muestra.
 */
@Component
public class LecturaDeRetiroRepositorio {

    public Optional<LecturaDeRetiro> leer(DSLContext dsl, UUID ordenId) {
        return dsl.fetchOptional(
                        """
                        SELECT o.id, o.estado, o.cuenta_billetera_id, o.solicitada_por, o.monto_solicitado,
                               o.costo_retiro, o.monto_neto, o.moneda, o.mfa_verificado,
                               o.solicitada_en, o.ventana_enfriamiento_hasta,
                               i.usuario_id AS titular_id, i.socio_comercial_id AS titular_socio, i.tipo, i.entidad_financiera, i.enmascarado,
                               i.titular_nombre, i.titular_coincide, i.moneda AS i_moneda, i.verificado_en,
                               i.bloqueado_hasta, o.motivo_retencion
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.instrumento_fondeo i ON i.id = o.instrumento_destino_id
                         WHERE o.id = ?""",
                        ordenId)
                .map(r -> new LecturaDeRetiro(
                        r.get("id", UUID.class),
                        r.get("estado", String.class),
                        r.get("cuenta_billetera_id", UUID.class),
                        r.get("solicitada_por", UUID.class),
                        r.get("monto_solicitado", BigDecimal.class),
                        r.get("costo_retiro", BigDecimal.class),
                        r.get("monto_neto", BigDecimal.class),
                        r.get("moneda", String.class).trim(),
                        Boolean.TRUE.equals(r.get("mfa_verificado", Boolean.class)),
                        r.get("solicitada_en", OffsetDateTime.class),
                        r.get("ventana_enfriamiento_hasta", OffsetDateTime.class),
                        r.get("titular_id", UUID.class),
                        r.get("titular_socio", UUID.class),
                        r.get("tipo", String.class),
                        r.get("entidad_financiera", String.class),
                        r.get("enmascarado", String.class),
                        r.get("titular_nombre", String.class),
                        Boolean.TRUE.equals(r.get("titular_coincide", Boolean.class)),
                        r.get("i_moneda", String.class).trim(),
                        r.get("verificado_en", OffsetDateTime.class),
                        r.get("bloqueado_hasta", OffsetDateTime.class),
                        r.get("motivo_retencion", String.class)));
    }

    /** De quien es la cuenta leida: una persona, o un negocio. La base exige exactamente uno. */
    public record Afectado(UUID usuarioId, UUID socioId) {}

    /** Quien leyo la cuenta de destino de quien, cuando, desde donde y para que. Nunca el dato en si. */
    public void registrarLectura(
            DSLContext dsl, UUID consultor, Afectado afectado, UUID ordenId, String ip, OffsetDateTime ahora) {
        registrarLectura(
                dsl, consultor, afectado, "Segunda firma del retiro " + ordenId + " (CU-11, ADR-049)", ip, ahora);
    }

    public void registrarLectura(
            DSLContext dsl, UUID consultor, Afectado afectado, String justificacion, String ip, OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultor)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), afectado.usuarioId())
                .set(DSL.field(DSL.name("socio_afectado_id"), UUID.class), afectado.socioId())
                .set(DSL.field(DSL.name("tipo_dato"), String.class), "CUENTA_BANCARIA")
                .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                .set(DSL.field(DSL.name("justificacion"), String.class), justificacion)
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }
}
