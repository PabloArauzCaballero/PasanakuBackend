package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AccesosParaRecargo;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CuotasDelRetiradoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.PersonasDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.RecargoPorDescargoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * R-GRP-26 · el aviso de suspension llego tarde: los recargos sin pagar creados durante esa suspension (hasta que volvio) se
 * anulan, una sola vez.
 * Generarlos no dejo asiento (igual que en {@link QuitarRecargoPorDescargo}), asi que no hay contra-asiento que escribir.
 * La cuota vuelve a quedar disponible para la corrida diaria, que ya descuenta los dias suspendidos.
 */
@Component
public class AnularRecargosDeLaSuspension {

    private static final String MOTIVO = "R-GRP-26: la cuenta estaba suspendida cuando se sumo el recargo";

    private final ObligacionRepositorio obligaciones;
    private final AuditoriaRepositorio auditoria;
    private final Outbox outbox;
    private final Consumidos consumidos = new Consumidos("aportes");
    private final Reloj reloj;
    private final AccesosParaRecargo accesos = new AccesosParaRecargo();
    private final CuotasDelRetiradoRepositorio cuotas = new CuotasDelRetiradoRepositorio();
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();
    private final PersonasDeAportesRepositorio personas = new PersonasDeAportesRepositorio();
    private final RecargoPorDescargoRepositorio turnos = new RecargoPorDescargoRepositorio();

    public AnularRecargosDeLaSuspension(
            ObligacionRepositorio obligaciones, AuditoriaRepositorio auditoria, Outbox outbox, Reloj reloj) {
        this.obligaciones = obligaciones;
        this.auditoria = auditoria;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** @return cuantos anulo */
    int desde(DSLContext dsl, UUID usuarioId, OffsetDateTime suspendidaDesde, UUID correlationId) {
        turnos.turno(dsl);
        int anulados = 0;
        for (UUID id : accesos.recargosDelTramo(dsl, usuarioId, suspendidaDesde)) {
            boolean suyo = personas.deLaCuota(dsl, id).filter(usuarioId::equals).isPresent();
            if (!suyo) {
                continue;
            }
            var recargo = obligaciones.bloquear(dsl, id).orElseThrow();
            if (enProceso.hayEn(dsl, id)) {
                continue;
            }
            var seDebia = recargo.saldo().pendiente();
            if (!Datos.comoSistema(dsl, () -> cuotas.anular(dsl, id))) {
                continue;
            }
            // La marca puede estar de antes (anulado, repuesto y vuelto a anular): anular ya es de una sola vez.
            consumidos.registrar(dsl, id, AccesosParaRecargo.ANULADO_POR_SUSPENSION);
            consumidos.registrar(dsl, id, AccesosParaRecargo.REPONIBLE);
            auditoria.registrar(
                    dsl,
                    "obligacion_aporte",
                    id,
                    "CAMBIO_ESTADO",
                    null,
                    "SISTEMA",
                    correlationId,
                    "{\"estado\":\"%s\"}".formatted(recargo.estado()),
                    "{\"estado\":\"%s\"}"
                            .formatted(obligaciones.ver(dsl, id).orElseThrow().estado()),
                    MOTIVO,
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            avisarAnulado(dsl, id, usuarioId, seDebia, correlationId);
            anulados++;
        }
        return anulados;
    }

    /**
     * Los dos avisos llegaron tarde y en orden: al anotar la suspension todavia no se sabia que habia vuelto. Se repone, una
     * sola vez y avisando, lo que se anulo y se habia creado un dia en que la cuenta no estaba frenada y la cuota ya estaba
     * atrasada sin contar los dias frenados. Lo anulado en parte (habia un pago) queda.
     */
    int reponer(DSLContext dsl, UUID usuarioId, UUID correlationId) {
        turnos.turno(dsl);
        int repuestos = 0;
        for (var recargo : accesos.anuladosPorSuspension(dsl, usuarioId)) {
            var creado = recargo.vence().minusDays(1);
            long atraso = ChronoUnit.DAYS.between(recargo.finDeGracia(), creado)
                    - accesos.diasFrenados(dsl, usuarioId, recargo.finDeGracia(), creado);
            if (!personas.deLaCuota(dsl, recargo.id()).filter(usuarioId::equals).isPresent()
                    || accesos.diasFrenados(dsl, usuarioId, creado.minusDays(1), creado) > 0
                    || atraso <= 0
                    || !consumidos.registrar(dsl, recargo.id(), AccesosParaRecargo.REPUESTO)
                    || !Datos.comoSistema(dsl, () -> accesos.reponer(dsl, recargo.id()))) {
                continue;
            }
            var repuesto = obligaciones.ver(dsl, recargo.id()).orElseThrow();
            auditoria.registrar(
                    dsl,
                    "obligacion_aporte",
                    recargo.id(),
                    "CAMBIO_ESTADO",
                    null,
                    "SISTEMA",
                    correlationId,
                    "{\"estado\":\"ANULADO\"}",
                    "{\"estado\":\"%s\"}".formatted(repuesto.estado()),
                    "R-GRP-26: se creo despues de que la cuenta volviera",
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            avisarRepuesto(dsl, recargo.id(), usuarioId, repuesto.saldo().pendiente(), correlationId);
            repuestos++;
        }
        return repuestos;
    }

    private void avisarAnulado(DSLContext dsl, UUID recargoId, UUID usuarioId, Dinero monto, UUID correlationId) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "aportes.recargo_anulado",
                        "obligacion_aporte",
                        recargoId,
                        Map.of(
                                "obligacionId", recargoId.toString(),
                                "usuarioId", usuarioId.toString(),
                                "monto", monto.monto().toPlainString(),
                                "moneda", monto.moneda().name(),
                                "porSuspension", "true",
                                "despuesDeReponer", String.valueOf(accesos.yaRepuesto(dsl, recargoId))),
                        correlationId));
    }

    private void avisarRepuesto(DSLContext dsl, UUID recargoId, UUID usuarioId, Dinero monto, UUID correlationId) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "aportes.recargo_repuesto",
                        "obligacion_aporte",
                        recargoId,
                        Map.of(
                                "obligacionId", recargoId.toString(),
                                "usuarioId", usuarioId.toString(),
                                "monto", monto.monto().toPlainString(),
                                "moneda", monto.moneda().name()),
                        correlationId));
    }
}
