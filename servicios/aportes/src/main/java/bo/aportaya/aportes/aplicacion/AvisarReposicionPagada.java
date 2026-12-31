package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.CoberturaEnLaCuotaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-056 · el dinero de una reposicion ya entro a la billetera del fondo ({@code aporte_aplicado} con
 * {@code destino = FONDO_REPOSICION}). Se le dice a garantia de que cuota cubierta era, para que descuente la deuda: el
 * libro solo conoce la cuota hija.
 */
@Service
public class AvisarReposicionPagada {

    public static final String CONSUMIDOR = "aportes.reposicion-pagada";
    public static final String EVENTO = "aportes.reposicion_pagada";

    public static final String APORTE_PAGADO = "aportes.aporte_al_fondo_pagado";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000c0bf");

    public record Aplicada(
            UUID eventoId, UUID correlationId, UUID obligacionId, UUID pagoId, UUID transaccionId, Dinero monto) {}

    private final Datos datos;
    private final ObligacionRepositorio obligaciones;
    private final CoberturaEnLaCuotaRepositorio coberturas;
    private final Consumidos consumidos;
    private final Outbox outbox;

    public AvisarReposicionPagada(
            Datos datos,
            ObligacionRepositorio obligaciones,
            CoberturaEnLaCuotaRepositorio coberturas,
            Consumidos consumidos,
            Outbox outbox) {
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.coberturas = coberturas;
        this.consumidos = consumidos;
        this.outbox = outbox;
    }

    /** {@code false}: ya se habia avisado, o la cuota no es una reposicion. */
    @Transactional
    public boolean avisar(Aplicada a) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(a.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            var origen = coberturas.cuotaQueSeCubrio(dsl, a.obligacionId());
            if (origen.isEmpty() || !consumidos.registrar(dsl, a.eventoId(), CONSUMIDOR)) {
                return false;
            }
            var cuota = obligaciones.ver(dsl, a.obligacionId()).orElseThrow();
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            EVENTO,
                            "obligacion_aporte",
                            origen.get(),
                            Map.of(
                                    "grupoId", cuota.grupoId().toString(),
                                    "obligacionId", origen.get().toString(),
                                    "participanteId", cuota.participanteId().toString(),
                                    "pagoId", a.pagoId().toString(),
                                    "transaccionId", a.transaccionId().toString(),
                                    "monto", a.monto().monto().toPlainString(),
                                    "moneda", a.monto().moneda().name()),
                            a.correlationId()));
            return true;
        });
    }

    /** El aporte al fondo ya entro a su billetera: se dice de quien es, para devolverselo al cierre. */
    @Transactional
    public boolean avisarAporte(Aplicada a) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(a.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            var cuota = obligaciones.ver(dsl, a.obligacionId()).orElseThrow();
            if (!CoberturaEnLaCuotaRepositorio.APORTE_AL_FONDO.equals(cuota.tipo())
                    || !consumidos.registrar(dsl, a.eventoId(), CONSUMIDOR)) {
                return false;
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            APORTE_PAGADO,
                            "obligacion_aporte",
                            cuota.id(),
                            Map.of(
                                    "grupoId", cuota.grupoId().toString(),
                                    "participanteId", cuota.participanteId().toString(),
                                    "transaccionId", a.transaccionId().toString(),
                                    "monto", a.monto().monto().toPlainString(),
                                    "moneda", a.monto().moneda().name()),
                            a.correlationId()));
            return true;
        });
    }
}
