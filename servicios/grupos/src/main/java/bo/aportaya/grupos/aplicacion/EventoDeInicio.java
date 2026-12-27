package bo.aportaya.grupos.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;

/**
 * {@code grupos.grupo_iniciado}, el evento del inicio del grupo ({@link CU69IniciarGrupo}). Separado del caso de uso
 * para que cada pieza quede por debajo del tamaño de la casa; el contenido y el momento no cambian: va por outbox en
 * la MISMA transaccion del inicio.
 */
final class EventoDeInicio {

    private EventoDeInicio() {}

    /**
     * R-GRP-20 (decision del dueño 2026-10-30): la cuota 1 nace al iniciar. En la MISMA transaccion, con el grupo ya
     * achicado y su calendario armado, se publica por outbox {@code grupos.grupo_iniciado} con todo lo que {@code aportes}
     * necesita para abrir la obligacion de la cuota 1 de cada cupo sin preguntar nada: el periodo 1 con sus fechas y los
     * cupos OCUPADO ya renumerados 1..N con su titular y su aporte (un consumidor no tiene el token de nadie). Importes
     * como cadena de dos decimales. El reintento con la misma clave sale antes de llegar aca: un inicio, un evento.
     * Pacto: {@code contratos/pactos/grupos-aportes-grupo-iniciado.json}.
     */
    static void emitir(
            DSLContext dsl,
            Outbox outbox,
            UUID grupoId,
            Record g,
            int ocupados,
            OffsetDateTime ahora,
            ContextoSesion ctx) {
        Record periodo = dsl.fetchOne(
                """
                SELECT id, fecha_inicio, fecha_limite_pago, fecha_fin_gracia, fecha_entrega_prevista
                  FROM grupos.periodo WHERE grupo_id = ? AND numero = 1
                """,
                grupoId);
        if (periodo == null) {
            // El calendario se genero recien, en esta transaccion: sin periodo 1 el inicio no es tal.
            throw new IllegalStateException("El grupo " + grupoId + " se inicio sin periodo 1.");
        }
        // NUMERIC(14,2) en la base: la escala ya es 2, UNNECESSARY lo afirma en vez de redondear en silencio (regla
        // 91).
        String montoAporte = g.get("monto_aporte", BigDecimal.class)
                .setScale(2, RoundingMode.UNNECESSARY)
                .toPlainString();
        List<Map<String, Object>> cupos = dsl.fetch(
                        """
                        SELECT c.id, c.numero, c.participante_id, p.usuario_id
                          FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id
                         WHERE c.grupo_id = ? AND c.estado = 'OCUPADO' ORDER BY c.numero
                        """,
                        grupoId)
                .map(c -> {
                    Map<String, Object> cupo = new LinkedHashMap<>();
                    cupo.put("cupoId", c.get("id", UUID.class).toString());
                    cupo.put("numero", c.get("numero", Integer.class));
                    cupo.put(
                            "participanteId",
                            c.get("participante_id", UUID.class).toString());
                    // A quien avisarle que el grupo se completo: notificaciones no puede preguntarlo.
                    cupo.put("usuarioId", c.get("usuario_id", UUID.class).toString());
                    cupo.put("montoAporte", montoAporte);
                    return cupo;
                });
        Map<String, Object> periodoUno = new LinkedHashMap<>();
        periodoUno.put("periodoId", periodo.get("id", UUID.class).toString());
        periodoUno.put("numero", 1);
        periodoUno.put(
                "fechaInicio", periodo.get("fecha_inicio", LocalDate.class).toString());
        periodoUno.put(
                "fechaLimitePago",
                periodo.get("fecha_limite_pago", LocalDate.class).toString());
        periodoUno.put(
                "fechaFinGracia",
                periodo.get("fecha_fin_gracia", LocalDate.class).toString());
        periodoUno.put(
                "fechaEntregaPrevista",
                periodo.get("fecha_entrega_prevista", LocalDate.class).toString());
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("grupoId", grupoId.toString());
        carga.put("grupoNombre", g.get("nombre", String.class));
        carga.put("moneda", g.get("moneda", String.class).trim());
        // R-GRP-24: el tope que fijo el grupo, en su moneda. Sin tope propio no viaja y aportes usa la politica
        // general.
        BigDecimal tope = g.get("tope_recargo_mora", BigDecimal.class);
        if (tope != null) {
            carga.put(
                    "topeRecargoMora",
                    tope.setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        }
        carga.put("cuposTotales", ocupados);
        carga.put("iniciadoEn", ahora.toString());
        carga.put("periodo", periodoUno);
        carga.put("cupos", cupos);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "grupos.grupo_iniciado",
                        "grupo",
                        grupoId,
                        carga,
                        UUID.fromString(ctx.traza().id())));
    }
}
