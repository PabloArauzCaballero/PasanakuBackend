package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.nucleofinanciero.socios.dominio.MovimientoDeSocio.Cursor;
import bo.aportaya.nucleofinanciero.socios.dominio.RetiroEnviado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-149 · los retiros de un negocio que pudieron salir desde una hora, y el rastro de quien los miro. */
@Component
public class RetirosEnviadosRepositorio {

    /**
     * De mas antes que de menos: tambien el que sigue en curso o se pago despues de esa hora, aunque se haya mandado antes o no
     * tenga hora de envio. Uno mandado antes y rechazado no figura: esa plata volvio a la billetera, no salio.
     */
    public List<RetiroEnviado> desde(
            DSLContext dsl, UUID socioId, OffsetDateTime desde, Optional<Cursor> despuesDe, int limite) {
        OffsetDateTime corte = despuesDe.map(Cursor::registradoEn).orElse(null);
        return dsl.fetch(
                        """
                        SELECT o.id, o.estado, o.monto_neto, o.moneda, o.solicitada_en, o.enviada_en, o.pagada_en
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE c.tipo = 'SOCIO_COMERCIAL' AND c.socio_comercial_id = ?
                           AND (o.enviada_en >= CAST(? AS timestamptz) OR o.estado = 'EN_PROCESO'
                                OR o.pagada_en >= CAST(? AS timestamptz))
                           AND (CAST(? AS timestamptz) IS NULL
                                OR (o.solicitada_en, o.id) > (CAST(? AS timestamptz), CAST(? AS uuid)))
                         ORDER BY o.solicitada_en, o.id
                         LIMIT ?
                        """,
                        socioId,
                        desde,
                        desde,
                        corte,
                        corte,
                        despuesDe.map(Cursor::id).orElse(null),
                        limite)
                .map(f -> new RetiroEnviado(
                        f.get("id", UUID.class),
                        f.get("estado", String.class),
                        Dinero.de(
                                f.get("monto_neto", BigDecimal.class),
                                Moneda.valueOf(f.get("moneda", String.class).strip())),
                        f.get("solicitada_en", OffsetDateTime.class),
                        Optional.ofNullable(f.get("enviada_en", OffsetDateTime.class)),
                        Optional.ofNullable(f.get("pagada_en", OffsetDateTime.class))));
    }

    /**
     * En la bitacora y no en el registro de accesos de una persona: ese nombraria como afectado a alguien del negocio (deber de
     * reserva).
     */
    public void anotarLectura(
            DSLContext dsl, UUID socioId, UUID actor, String rol, UUID correlacion, OffsetDateTime desde, int vistos) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id, valor_nuevo, motivo,
                     fecha_hora)
                VALUES (gen_random_uuid(), 'socio_comercial', ?, 'ACCESO_DATOS', ?, ?, 'PANEL_ADMIN', ?,
                        jsonb_build_object('desde', CAST(? AS timestamptz), 'vistos', CAST(? AS int)),
                        'consultarRetirosEnviadosDesde', now())
                """,
                socioId,
                actor,
                rol,
                correlacion,
                desde,
                vistos);
    }
}
