package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.TurnosEntregadosRepositorio.Entregado;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * {@code entregas.turno_entregado}: el banco confirmo la entrega de ESE turno. Lo escucha {@code grupos}, que marca el turno
 * cobrado y el periodo liquidado (pacto {@code entregas-grupos-turno-entregado.json}).
 *
 * <p>Va aparte de {@code entregas.desembolso_acreditado} a proposito: aquel lleva el asiento que escribe el mayor, y completar
 * lo ya pasado ({@link CompletarTurnosEntregados}) repitiendolo podria asentar dos veces. Este no lleva importes;
 * de la persona, solo su participante: con el, {@code grupos} no le anuncia ademas la devolucion a quien ya cobro.
 */
final class TurnoEntregado {

    static final String TIPO = "entregas.turno_entregado";

    private TurnoEntregado() {}

    static void emitir(DSLContext dsl, Outbox outbox, Entregado entrega, OffsetDateTime entregadoEn, UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        TIPO,
                        "entrega_fondo",
                        entrega.entregaId(),
                        Map.of(
                                "entregaId", entrega.entregaId().toString(),
                                "grupoId", entrega.grupoId().toString(),
                                "periodoId", entrega.periodoId().toString(),
                                "turnoId", entrega.turnoId().toString(),
                                "participanteId", entrega.participanteId().toString(),
                                "entregadoEn", entregadoEn.toString()),
                        correlacion));
    }
}
