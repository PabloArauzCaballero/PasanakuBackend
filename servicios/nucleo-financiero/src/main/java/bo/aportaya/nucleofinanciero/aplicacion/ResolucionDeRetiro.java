package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.EstadoDeRetiro;
import bo.aportaya.nucleofinanciero.infraestructura.ConsumoDeRetirosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.Counter;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class ResolucionDeRetiro {
    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final OrdenRetiroRepositorio ordenes;
    private final CU13RetenerSaldo retenciones;
    private final LibroDeBilletera libro;
    private final Outbox outbox;
    private final Reloj reloj;
    private final UUID cuentaPuenteDeCustodia;
    private final CupoDeRetiro cupo = new CupoDeRetiro();
    private final ConsumoDeRetirosRepositorio retiros = new ConsumoDeRetirosRepositorio();
    private final Counter retirosRechazados;
    private final AsientoEspejoDeSalida asientos;
    private final bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio sistema =
            new bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio();

    @SuppressWarnings("checkstyle:ParameterNumber")
    ResolucionDeRetiro(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            OrdenRetiroRepositorio ordenes,
            CU13RetenerSaldo retenciones,
            LibroDeBilletera libro,
            Outbox outbox,
            Reloj reloj,
            UUID cuentaPuenteDeCustodia,
            Counter retirosRechazados,
            AsientoEspejoDeSalida asientos) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.ordenes = ordenes;
        this.retenciones = retenciones;
        this.libro = libro;
        this.outbox = outbox;
        this.reloj = reloj;
        this.cuentaPuenteDeCustodia = cuentaPuenteDeCustodia;
        this.retirosRechazados = retirosRechazados;
        this.asientos = asientos;
    }

    /**
     * El proveedor pago: la retencion se **ejecuta** y el libro registra la salida.
     *
     * <p>Ejecutar y no liberar: el importe se consumio de verdad. Liberarlo devolveria
     * al disponible una plata que ya salio del sistema.
     */
    public CU11RetirarSaldo.SalidaPago confirmarPago(UUID ordenId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var orden = ordenes.ver(dsl, ordenId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(11, 1), "Esa orden no existe."));

            // H3.S1.M3: EN_PROCESO, no PENDIENTE — el pago solo se confirma DESPUES
            // de que instruirPago mando la orden al proveedor.
            if (!ordenes.pasarA(dsl, ordenId, EstadoDeRetiro.EN_PROCESO.name(), "PAGADA", ahora)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(11, 9),
                        "Esa orden esta " + orden.estado()
                                + ": solo se puede confirmar el pago de una orden EN_PROCESO.");
            }

            orden.retencionId().ifPresent(id -> retenciones.ejecutarDentroDe(dsl, id, ahora, ctx));

            // H4.S2.M3: confirmarPago tambien lo llama ReconciliacionDeRetiros con un
            // ContextoSesion.deSistema(...) — su usuarioId es un identificador de
            // PROCESO, no una fila real de identidad.usuario, asi que escribirlo en
            // iniciada_por (FK a identidad.usuario) violaria la restriccion. Mismo
            // patron que CU24RegistrarAsiento.iniciadaPor: sistema -> sin autor humano,
            // no un autor inventado. El canal tambien lo delata: BATCH, no API.
            var patas = patasDelPago(dsl, orden);
            // El asiento PRIMERO: el movimiento es append-only y nace enlazado a el. Solo el retiro de una PERSONA; el
            // del
            // socio lo asienta su propio consumidor (AsentarEnElMayorLoDelSocio) y aca saldria dos veces.
            UUID transaccionId = UUID.randomUUID();
            boolean dePersona = cuentas.ver(dsl, orden.cuentaId()).orElseThrow().usuarioId() != null;
            Optional<UUID> asiento = dePersona
                    ? Optional.of(asientos.asentar(
                            dsl, transaccionId, orden.cuentaId(), patas, "Retiro de saldo, orden " + orden.id(), ctx))
                    : Optional.empty();
            libro.registrarVinculada(
                    dsl,
                    transaccionId,
                    "RETIRO",
                    "ORDEN_RETIRO",
                    orden.id(),
                    ctx.esSistema() ? "BATCH" : "API",
                    orden.solicitado(),
                    "retiro:" + orden.id(),
                    ctx.esSistema() ? Optional.empty() : Optional.of(ctx.usuarioId()),
                    patas,
                    new LibroDeBilletera.Vinculos(Optional.empty(), asiento),
                    ahora);
            // orden_retiro.transaccion_id dice que asiento pago la orden: repetir el despacho devuelve ese id.
            ordenes.vincularTransaccion(dsl, orden.id(), transaccionId);
            var despues = cuentas.ver(dsl, orden.cuentaId()).orElseThrow();
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.retiro_pagado",
                            "orden_retiro",
                            orden.id(),
                            Map.of(
                                    "transaccionId",
                                    transaccionId.toString(),
                                    "cuentaBilleteraId",
                                    orden.cuentaId().toString(),
                                    "usuarioId",
                                    orden.solicitadaPor().toString(),
                                    "titularTipo",
                                    despues.titularTipo(),
                                    "monto",
                                    orden.solicitado().toString(),
                                    "moneda",
                                    orden.solicitado().moneda().name()),
                            UUID.fromString(ctx.traza().id())));
            return new CU11RetirarSaldo.SalidaPago(orden.id(), transaccionId, despues.disponible());
        });
    }

    /**
     * F1.L4.M23 · Las patas del pago: la persona paga el BRUTO; a custodia sale el NETO y la diferencia (el costo fijo del
     * servicio) es ingreso de la plataforma. Debitos = creditos = bruto: asi la linea del costo tiene cuenta (91.3.4) y el
     * mayor cuadra. Sin costo no hay tercera pata (una pata en cero no es un asiento). Sin cuenta de ingresos activa en esa
     * moneda no se adivina otra: se rechaza y el pago no ocurre.
     */
    private List<Pata> patasDelPago(org.jooq.DSLContext dsl, OrdenRetiroRepositorio.Orden orden) {
        var patas = new java.util.ArrayList<Pata>();
        patas.add(Pata.debito(orden.cuentaId(), orden.solicitado(), "Retiro pagado"));
        patas.add(Pata.credito(cuentaPuenteDeCustodia, orden.neto(), "Salida hacia custodia"));
        if (!orden.costo().esCero()) {
            patas.add(Pata.credito(ingresos(dsl, orden.costo()), orden.costo(), "Costo del retiro"));
        }
        return patas;
    }

    private UUID ingresos(org.jooq.DSLContext dsl, bo.aportaya.plataforma.dominio.Dinero costo) {
        return sistema.ingresosDePlataforma(dsl, costo.moneda())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(13, 7),
                        "No hay la cuenta de ingresos activa en " + costo.moneda()
                                + ": el retiro no se puede asentar."));
    }

    /** Antes de retener: que el pago de este retiro se vaya a poder asentar cuando el proveedor lo confirme. */
    void exigirAsentable(org.jooq.DSLContext dsl, UUID cuentaId, bo.aportaya.plataforma.dominio.Dinero costo) {
        var otras = costo.esCero()
                ? List.of(cuentaPuenteDeCustodia)
                : List.of(cuentaPuenteDeCustodia, ingresos(dsl, costo));
        asientos.exigirMapeo(dsl, cuentaId, costo.moneda(), otras);
    }

    /**
     * El proveedor rechazo en firme: la retencion se **libera** y el saldo vuelve.
     *
     * <p>No se escribe ningun movimiento: la plata nunca salio. Registrar un debito y
     * su reverso por algo que no ocurrio ensuciaria el extracto de la persona con dos
     * lineas que no explican nada.
     */
    public CU11RetirarSaldo.SalidaRechazo rechazar(UUID ordenId, String motivo, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var orden = ordenes.ver(dsl, ordenId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(11, 1), "Esa orden no existe."));

            // H3.S1.M3: RECHAZADA es alcanzable desde AUTORIZADA (el proveedor
            // rechazo apenas se le instruyo) o desde EN_PROCESO (rechazo firme
            // resuelto mas tarde, via reconciliacion) — nunca desde PAGADA.
            boolean rechazada = ordenes.pasarA(dsl, ordenId, EstadoDeRetiro.AUTORIZADA.name(), "RECHAZADA", ahora)
                    || ordenes.pasarA(dsl, ordenId, EstadoDeRetiro.EN_PROCESO.name(), "RECHAZADA", ahora);
            if (!rechazada) {
                throw new ErrorDeNegocio(
                        CodigoError.de(11, 1), "Esa orden esta " + orden.estado() + ": no se puede rechazar.");
            }
            orden.retencionId().ifPresent(id -> retenciones.liberarDentroDe(dsl, id, ctx));
            // El cupo vuelve porque la orden dejo de contar, en el dia y el mes en que se pidio. Aca solo se deja
            // escrito.
            Datos.comoSistema(dsl, () -> {
                var cuenta = cuentas.bloquear(dsl, orden.cuentaId()).orElseThrow();
                return cupo.anotar(dsl, cuenta, retiros.pedidaEn(dsl, ordenId), ahora);
            });

            var despues = cuentas.ver(dsl, orden.cuentaId()).orElseThrow();
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.retiro_rechazado",
                            "orden_retiro",
                            orden.id(),
                            Map.of(
                                    "cuentaBilleteraId", orden.cuentaId().toString(),
                                    "usuarioId", orden.solicitadaPor().toString(),
                                    "titularTipo", despues.titularTipo(),
                                    "monto", orden.solicitado().toString(),
                                    "moneda", orden.solicitado().moneda().name(),
                                    "motivo", motivo),
                            UUID.fromString(ctx.traza().id())));

            retirosRechazados.increment();

            return new CU11RetirarSaldo.SalidaRechazo(orden.id(), motivo, despues.disponible());
        });
    }
}
