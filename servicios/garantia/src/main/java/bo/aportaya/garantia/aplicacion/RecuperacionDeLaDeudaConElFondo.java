package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AsientosDeLaCobertura;
import bo.aportaya.garantia.dominio.ImputacionDelPago;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F3.S3.M3 · lo que paga el moroso se imputa primero a su deuda con el fondo; el resto (si lo hay) se devuelve al
 * llamador para que lo aplique a la cuota. Idempotente por pago: el mismo pago dos veces no abona dos veces (indice
 * {@code uq_abono_recuperacion_clave}). Contrato que consume H3.S1.M6: {@link #deudaConElFondo}.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class RecuperacionDeLaDeudaConElFondo {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f2");

    private final Datos datos;
    private final DeudaRepositorio deudas;
    private final FondoRepositorio fondos;
    private final Outbox outbox;
    private final Reloj reloj;

    public RecuperacionDeLaDeudaConElFondo(
            Datos datos, DeudaRepositorio deudas, FondoRepositorio fondos, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.deudas = deudas;
        this.fondos = fondos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Cuanto debe el participante al fondo en esa moneda: lo que la deuda «se ve». */
    @Transactional(readOnly = true)
    public Dinero deudaConElFondo(UUID participanteId, Moneda moneda, UUID correlationId) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        return datos.conContexto(ctx, dsl -> deudas.deLosParticipantes(dsl, participanteId).stream()
                .filter(d -> d.saldo().moneda() == moneda)
                .map(DeudaRepositorio.DeudaConElFondo::saldo)
                .reduce(Dinero.cero(moneda), Dinero::mas));
    }

    public record Resultado(Dinero aplicadoALaDeuda, Dinero aLaCuota, boolean duplicado) {}

    @Transactional
    public Resultado imputar(UUID participanteId, UUID pagoId, Dinero pago, UUID correlationId) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        return datos.conContexto(ctx, dsl -> {
            var vivas = deudas.bloquearLasDelParticipante(dsl, participanteId).stream()
                    .filter(d -> d.saldo().moneda() == pago.moneda())
                    .toList();
            Dinero restante = pago;
            Dinero aplicado = Dinero.cero(pago.moneda());
            var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            for (var deuda : vivas) {
                if (restante.esCero()) {
                    break;
                }
                var imputacion = ImputacionDelPago.de(restante, deuda.saldo());
                if (imputacion.aLaDeuda().esCero()) {
                    continue;
                }
                var fondo = fondos.bloquear(
                                dsl,
                                fondos.delGrupo(dsl, deuda.grupoId())
                                        .orElseThrow()
                                        .id())
                        .orElseThrow();
                String clave = "ABONO|PAGO|" + pagoId;
                Dinero saldoDeuda = deuda.saldo().menos(imputacion.aLaDeuda());
                var movimiento = fondos.registrarMovimiento(
                        dsl,
                        fondo.id(),
                        "RECUPERACION_ACREDITADA",
                        imputacion.aLaDeuda(),
                        fondo.saldoDisponible().mas(imputacion.aLaDeuda()),
                        "DEUDA",
                        deuda.id(),
                        "Recuperacion de una cobertura",
                        null,
                        clave + "|" + deuda.id(),
                        ahora);
                if (movimiento.isEmpty()) {
                    // El mismo pago ya se imputo a esta deuda: no se abona dos veces (regla 91.1.4).
                    return new Resultado(Dinero.cero(pago.moneda()), pago, true);
                }
                deudas.registrarAbono(
                        dsl, deuda.id(), pagoId, imputacion.aLaDeuda(), saldoDeuda, movimiento.get(), clave, ahora);
                if (!deudas.abonar(dsl, deuda.id(), imputacion.aLaDeuda(), deuda.version())
                        || !fondos.acreditarRecuperacion(dsl, fondo.id(), imputacion.aLaDeuda(), fondo.version())) {
                    throw new IllegalStateException("La deuda o el fondo cambiaron de version bajo candado.");
                }
                var asientos = new AsientosDeLaCobertura(imputacion.aLaDeuda());
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "garantia.deuda_abonada",
                                "deuda_participante",
                                deuda.id(),
                                Map.of(
                                        "pagoId", pagoId.toString(),
                                        "monto", imputacion.aLaDeuda().toString(),
                                        "moneda", pago.moneda().name(),
                                        "asiento", Map.of("partidas", asientos.pagoDeLaDeuda())),
                                correlationId));
                aplicado = aplicado.mas(imputacion.aLaDeuda());
                restante = imputacion.aLaCuota();
            }
            return new Resultado(aplicado, restante, false);
        });
    }
}
