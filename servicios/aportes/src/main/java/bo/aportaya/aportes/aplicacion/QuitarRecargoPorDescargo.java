package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AccesosParaRecargo;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CuotasDelRetiradoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.RecargoPorDescargoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-25 · {@code garantia.atraso_desestimado}: a la persona le dieron la razon, asi que el recargo por mora de esa cuota no se
 * le cobra (DECISIONES, AMB-L1-1). Antes nadie escuchaba, y lo seguia debiendo.
 *
 * <ul>
 *   <li><b>Impago</b>: queda {@code ANULADO}. Generarlo no dejo asiento, asi que no hay contra-asiento que hacer.
 *   <li><b>Pagado, entero o en parte</b>: no se devuelve solo. Queda en la lista de Tesoreria y vuelve por CU-19, entre dos
 *       personas, con su contra-asiento; despues queda {@code ANULADO}.
 *   <li><b>Una sola vez</b>: la marca es por cuota. Repetido, desordenado o por dos caminos, el efecto es uno.
 *   <li><b>Antes de que exista el recargo</b>: con la marca, la corrida diaria no lo crea.
 *   <li><b>Con un pago esperando el debito no se toca</b>: lo termina {@link #retomar} cuando el pago se confirma o se rechaza.
 * </ul>
 */
@Service
public class QuitarRecargoPorDescargo {

    public static final String CONSUMIDOR = "aportes.atraso-desestimado";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5ea");
    private static final String MOTIVO = "CU-25: se acepto el descargo o la apelacion de ese atraso";

    public record AtrasoDesestimado(UUID eventoId, UUID correlationId, UUID obligacionId, UUID usuarioId) {}

    /** {@code nuevo} falso: el aviso ya se habia procesado. */
    public record Salida(boolean nuevo, int recargos) {}

    private final Datos datos;
    private final AccesosParaRecargo accesos = new AccesosParaRecargo();
    private final ObligacionRepositorio obligaciones;
    private final RecargoPorDescargoRepositorio recargos;
    private final AuditoriaRepositorio auditoria;
    private final Outbox outbox;
    private final Consumidos consumidos;
    private final Reloj reloj;
    private final CuotasDelRetiradoRepositorio cuotas = new CuotasDelRetiradoRepositorio();
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public QuitarRecargoPorDescargo(
            Datos datos,
            ObligacionRepositorio obligaciones,
            RecargoPorDescargoRepositorio recargos,
            AuditoriaRepositorio auditoria,
            Outbox outbox,
            Consumidos consumidos,
            Reloj reloj) {
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.recargos = recargos;
        this.auditoria = auditoria;
        this.outbox = outbox;
        this.consumidos = consumidos;
        this.reloj = reloj;
    }

    @Transactional
    public Salida procesar(AtrasoDesestimado e) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            recargos.turno(dsl);
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return new Salida(false, 0);
            }
            UUID cuotaId = recargos.cuotaDe(dsl, e.obligacionId());
            consumidos.registrar(dsl, cuotaId, RecargoPorDescargoRepositorio.MARCA);
            var deLaCuota = recargos.deLaCuota(dsl, cuotaId);
            return new Salida(true, quitar(dsl, deLaCuota, Optional.of(e.usuarioId()), e.correlationId()));
        });
    }

    /** Los que esperaban un pago que ya se resolvio. Repetirlo no cambia nada. */
    @Transactional
    public int retomar(int limite, Traza traza) {
        return datos.conContexto(
                ContextoSesion.deSistema(PROCESO, traza),
                dsl -> quitar(dsl, recargos.porTerminar(dsl, limite), Optional.empty(), UUID.fromString(traza.id())));
    }

    private int quitar(DSLContext dsl, List<UUID> ids, Optional<UUID> usuarioId, UUID correlationId) {
        int terminados = 0;
        for (UUID id : ids) {
            // El candado de un pago (CU-21): o se paga, o se anula.
            var recargo = obligaciones.bloquear(dsl, id).orElseThrow();
            if (enProceso.hayEn(dsl, id)) {
                continue;
            }
            Dinero seDebia = recargo.saldo().pendiente();
            // Si ya lo habia quitado una suspension, no hay una segunda anulacion que contar.
            boolean yaSeLoQuitaron = accesos.sigueQuitadoPorSuspension(dsl, id);
            if (cuotas.anular(dsl, id)) {
                // Rastro de un cambio automatico sobre una deuda (regla 90.2.7): sin persona y sin importes.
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
                                .formatted(
                                        obligaciones.ver(dsl, id).orElseThrow().estado()),
                        MOTIVO,
                        reloj.ahora().atOffset(ZoneOffset.UTC));
            }
            Dinero pagado = recargo.saldo().pagado();
            Optional<UUID> aQuien = usuarioId.or(() -> recargos.quienPago(dsl, id));
            if (aQuien.isPresent()
                    && consumidos.registrar(dsl, id, RecargoPorDescargoRepositorio.AVISADO)
                    && !(yaSeLoQuitaron && pagado.esCero())) {
                avisar(dsl, id, aQuien.get(), pagado.esCero() ? seDebia : pagado, !pagado.esCero(), correlationId);
            }
            terminados++;
        }
        return terminados;
    }

    private void avisar(
            DSLContext dsl, UUID recargoId, UUID usuarioId, Dinero monto, boolean porDevolver, UUID correlationId) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        porDevolver ? "aportes.recargo_por_devolver" : "aportes.recargo_anulado",
                        "obligacion_aporte",
                        recargoId,
                        Map.of(
                                "obligacionId", recargoId.toString(),
                                "usuarioId", usuarioId.toString(),
                                "monto", monto.monto().toPlainString(),
                                "moneda", monto.moneda().name(),
                                "porSuspension", "false",
                                "despuesDeReponer", String.valueOf(accesos.yaRepuesto(dsl, recargoId))),
                        correlationId));
    }
}
