package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio.Via;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H1.S2.M2 · {@code aportes.reembolso_ejecutado} devuelve el dinero a la billetera del participante y deja su
 * contra-asiento en el mayor, todo en UNA transaccion (regla 91).
 *
 * <p>Antes nadie consumia el evento: el reembolso quedaba {@code EJECUTADO} en {@code aportes} y ni la billetera ni el
 * mayor se enteraban. Decision tomada (opcion recomendada, sin confirmacion de Pablo): <b>el reembolso vuelve a la
 * billetera del participante</b> (es lo que el producto llama «devuelto en la billetera», R8-27), no sale al banco.
 *
 * <ul>
 *   <li><b>Espejo del cobro, por el importe reembolsado</b>: la transaccion de billetera es {@code DEVOLUCION} (debita la
 *       cuenta a la que fue el aporte —grupo o fondo— y acredita la del pagador) y el asiento es el INVERSO del asiento
 *       del aporte original, cuenta por cuenta, por el monto del reembolso. Un reembolso parcial deja un contra-asiento
 *       parcial: el original no se toca ni se borra (append-only).
 *   <li><b>Una sola vez</b>: la marca {@code evento_consumido} y la clave {@code reembolso-ejecutado:<reembolsoId>}
 *       (indice unico {@code uq_tx_idem}) van en la misma transaccion.
 *   <li><b>Sin dinero inventado</b>: si la cuenta del grupo no tiene saldo para devolver, NO se escribe nada y el evento
 *       NO se marca (AP-CU12-01): el reproceso lo aplica cuando haya fondos; no se deja un grupo en negativo.
 *   <li><b>Se avisa lo que se devolvio</b> ({@code reembolso_aplicado}, misma transaccion): si lo cobrado fue un recargo por
 *       mora, el dinero sale de la billetera del FONDO y garantia tiene que descontarlo del suyo.
 *   <li><b>Una devolucion por aporte</b> (R-BIL-51): si la cuota ya volvio al terminar el grupo o por un reverso, se rechaza
 *       para siempre y se avisa por {@code nucleo_financiero.reembolso_rechazado}.
 *   <li><b>La cuota pagada por QR</b> tambien vuelve al saldo de la persona ({@code D grupos / H usuarios}): entro desde un
 *       banco, pero esta en la custodia. Antes el evento se descartaba: {@code aportes} decia EJECUTADO y nadie devolvia nada.
 *       <i>Provisorio: el destino lo confirma el usuario.</i>
 *   <li><b>Alcance</b>: en cualquier otro canal no se inventa una contrapartida ({@link Resultado#CANAL_SIN_BILLETERA}). Si
 *       el cobro todavia no se consumio, se rechaza para reintentarse (AP-CU24-06).
 * </ul>
 */
@Service
public class ConsumoDeReembolsos {

    /** Quien consume, para la marca de eventos ya procesados. */
    public static final String CONSUMIDOR = "nucleo-financiero.reembolsos-ejecutados";

    private static final String CANAL_BILLETERA = ConsumoDeAportes.CANAL_BILLETERA_MOVIL;
    private static final String ORIGEN_TRANSACCION = "OBLIGACION_APORTE";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e3");

    public enum Resultado {
        APLICADO,
        DUPLICADO,
        YA_APLICADO,
        /** La plata de ese aporte ya volvio por otro camino: definitivo, {@code aportes} deshace lo suyo. */
        RECHAZADO,
        CANAL_SIN_BILLETERA
    }

    public record Salida(Resultado resultado, Optional<UUID> transaccionId, Optional<UUID> asientoId) {
        static Salida sinEfecto(Resultado r) {
            return new Salida(r, Optional.empty(), Optional.empty());
        }
    }

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final LibroDeBilletera libro;
    private final AporteAplicadoRepositorio aportes;
    private final CU24RegistrarAsiento cu24;
    private final AsientoRepositorio asientos;
    private final CuentaContableRepositorio plan;
    private final DestinoDelReembolso destinoDelReembolso;
    private final Outbox outbox;
    private final Reloj reloj;
    private final DevolucionRepositorio devoluciones = new DevolucionRepositorio();
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public ConsumoDeReembolsos(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            LibroDeBilletera libro,
            AporteAplicadoRepositorio aportes,
            CU24RegistrarAsiento cu24,
            AsientoRepositorio asientos,
            CuentaContableRepositorio plan,
            DestinoDelReembolso destinoDelReembolso,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.libro = libro;
        this.aportes = aportes;
        this.cu24 = cu24;
        this.asientos = asientos;
        this.plan = plan;
        this.destinoDelReembolso = destinoDelReembolso;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public Salida procesar(ReembolsoEjecutado r) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(r.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            boolean nuevo = consumidos.registrar(dsl, r.eventoId(), CONSUMIDOR);
            boolean porQr = ConsumoDeAportes.CANAL_QR.equals(r.canal());
            if (!CANAL_BILLETERA.equals(r.canal()) && !porQr) {
                return Salida.sinEfecto(nuevo ? Resultado.CANAL_SIN_BILLETERA : Resultado.DUPLICADO);
            }
            if (r.monto().esCero() || r.monto().esNegativo()) {
                throw new ErrorDeNegocio(CodigoError.de(24, 7), "El reembolso no es por un importe positivo.");
            }
            String clave = "reembolso-ejecutado:" + r.reembolsoId();
            Optional<UUID> sinTitular = Optional.empty();
            libro.bloquearIdempotencia(dsl, sinTitular, ORIGEN_TRANSACCION, clave);
            var previa = libro.porClaveIdempotencia(dsl, sinTitular, ORIGEN_TRANSACCION, clave);
            if (previa.isPresent()) {
                // Un pedido NUEVO de lo ya pagado: quien lo manda no se entero, se repite el aviso sin mover nada.
                // La reentrega del mismo evento no publica: su aviso ya salio con el outbox (pacto con garantia).
                if (nuevo) {
                    volverAConfirmar(dsl, r, previa.get());
                }
                return new Salida(nuevo ? Resultado.YA_APLICADO : Resultado.DUPLICADO, previa, Optional.empty());
            }
            if (!nuevo) {
                return Salida.sinEfecto(Resultado.DUPLICADO);
            }

            var aporte = aportes.delPago(dsl, r.pagoId())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(24, 6),
                            "El aporte que este reembolso devuelve todavia no esta aplicado: se reintenta.",
                            Map.of("pagoId", r.pagoId().toString())));
            var lineas = asientos.movimientosDe(dsl, aporte.asientoId());
            var delPagador = lineas.stream()
                    .filter(m -> m.debe().signum() > 0)
                    .findFirst()
                    .orElseThrow();
            var delDestino = lineas.stream()
                    .filter(m -> m.haber().signum() > 0)
                    .findFirst()
                    .orElseThrow();
            if (r.monto().monto().compareTo(delDestino.haber()) > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(24, 5),
                        "El reembolso supera el aporte que devuelve.",
                        Map.of("pagoId", r.pagoId().toString()));
            }

            var reciben = destinoDelReembolso.para(dsl, r, porQr, aporte, () -> codigo(dsl, delPagador.cuentaId()));
            UUID quienRecibe = reciben.billetera();

            // Las dos billeteras, bloqueadas en orden de identificador (como CU-12: sin abrazo mortal).
            List.of(quienRecibe, aporte.cuentaDestino()).stream().sorted().forEach(id -> cuentas.bloquear(dsl, id));
            // Con las billeteras tomadas: el cierre del grupo toma las mismas, asi que ya decidio o todavia no empezo.
            if (r.monto().monto().compareTo(devoluciones.devolvible(dsl, aporte.transaccionId())) > 0) {
                outbox.emitir(dsl, rechazo(r, devoluciones.dejoRestitucion(dsl, aporte.transaccionId())));
                return Salida.sinEfecto(Resultado.RECHAZADO);
            }
            var pagador = cuentas.ver(dsl, quienRecibe).orElseThrow();
            var destino = cuentas.ver(dsl, aporte.cuentaDestino()).orElseThrow();
            if (!pagador.operativa() || !destino.operativa()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 3),
                        "Una de las billeteras del reembolso no esta operativa.",
                        Map.of("pagoId", r.pagoId().toString()));
            }
            if (r.monto().esMayorQue(destino.disponible()) && !destino.permiteNegativo()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 1),
                        "La cuenta de destino del aporte no tiene saldo para devolver el reembolso: se reintenta.",
                        Map.of("pagoId", r.pagoId().toString()));
            }

            // El asiento PRIMERO (apunta a la transaccion que va a existir): el inverso del original, por este importe.
            UUID transaccionId = UUID.randomUUID();
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            String glosa = "Reembolso " + r.reembolsoId() + " del pago " + r.pagoId();
            BigDecimal monto = r.monto().monto();
            var asiento = cu24.ejecutar(
                    dsl,
                    new EntradaAsiento(
                            OrigenAsiento.PAGO,
                            transaccionId,
                            List.of(
                                    new Partida(
                                            codigo(dsl, delDestino.cuentaId()),
                                            monto,
                                            BigDecimal.ZERO,
                                            r.monto().moneda()),
                                    new Partida(
                                            reciben.cuentaContable(),
                                            BigDecimal.ZERO,
                                            monto,
                                            r.monto().moneda())),
                            glosa,
                            Optional.of(r.grupoId())),
                    ctx);
            libro.registrarVinculada(
                    dsl,
                    transaccionId,
                    "DEVOLUCION",
                    ORIGEN_TRANSACCION,
                    r.reembolsoId(),
                    "API",
                    r.monto(),
                    clave,
                    sinTitular,
                    List.of(
                            Pata.debito(aporte.cuentaDestino(), r.monto(), glosa),
                            Pata.credito(quienRecibe, r.monto(), glosa)),
                    new Vinculos(Optional.of(r.grupoId()), Optional.of(asiento.asientoId())),
                    ahora);
            outbox.emitir(dsl, AvisoDeReembolsoAplicado.de(r, aporte, delDestino.haber(), transaccionId));
            devoluciones.anotar(dsl, aporte.transaccionId(), Via.REEMBOLSO, r.monto(), transaccionId);
            return new Salida(Resultado.APLICADO, Optional.of(transaccionId), Optional.of(asiento.asientoId()));
        });
    }

    private void volverAConfirmar(org.jooq.DSLContext dsl, ReembolsoEjecutado r, UUID devolucion) {
        var aporte = aportes.delPago(dsl, r.pagoId()).orElseThrow();
        var original = asientos.movimientosDe(dsl, aporte.asientoId()).stream()
                .filter(m -> m.haber().signum() > 0)
                .findFirst()
                .orElseThrow()
                .haber();
        outbox.emitir(dsl, AvisoDeReembolsoAplicado.de(r, aporte, original, devolucion));
    }

    /** Con restitucion la persona no recibio nada: no se dice que ya se devolvio. */
    private static EventoDominio rechazo(ReembolsoEjecutado r, boolean enRestitucion) {
        return new EventoDominio(
                "nucleo_financiero.reembolso_rechazado",
                "reembolso",
                r.reembolsoId(),
                Map.of(
                        "reembolsoId", r.reembolsoId().toString(),
                        "pagoId", r.pagoId().toString(),
                        "motivo", String.valueOf(enRestitucion ? "APORTE_EN_RESTITUCION" : "APORTE_YA_DEVUELTO")),
                r.correlationId());
    }

    private String codigo(org.jooq.DSLContext dsl, UUID cuentaContableId) {
        return plan.codigoDe(dsl, cuentaContableId).orElseThrow();
    }
}
