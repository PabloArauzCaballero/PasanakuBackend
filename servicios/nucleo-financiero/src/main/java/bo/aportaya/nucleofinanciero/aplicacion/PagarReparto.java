package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Espera;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Tipo;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.nucleofinanciero.infraestructura.RepartoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-215 · paga lo anotado de un grupo que termino, en orden y mientras alcance su billetera. Cada pago es una transaccion con
 * su asiento (debe {@code SALDO_GRUPOS} / haber {@code SALDO_USUARIOS}) y se paga entero o no se paga: por eso no hay centavos
 * que repartir.
 *
 * <p>Si no alcanza para uno, los que siguen tampoco se pagan: el orden es una regla (primero las bolsas, despues las
 * devoluciones), no una preferencia. Si a uno le falta la billetera, su parte se aparta y los demas cobran.
 */
@Service
public class PagarReparto {

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5ea");

    private final RepartoRepositorio repartos;
    private final DestinoRepositorio destinos;
    private final CuentasDeSistemaRepositorio billeteras;
    private final CuentaBilleteraRepositorio cuentas;
    private final LibroDeBilletera libro;
    private final CU24RegistrarAsiento cu24;
    private final CuentasLogicas logicas;
    private final Outbox outbox;
    private final Reloj reloj;

    public PagarReparto(
            RepartoRepositorio repartos,
            DestinoRepositorio destinos,
            CuentasDeSistemaRepositorio billeteras,
            CuentaBilleteraRepositorio cuentas,
            LibroDeBilletera libro,
            CU24RegistrarAsiento cu24,
            CuentasLogicas logicas,
            Outbox outbox,
            Reloj reloj) {
        this.repartos = repartos;
        this.destinos = destinos;
        this.billeteras = billeteras;
        this.cuentas = cuentas;
        this.libro = libro;
        this.cu24 = cu24;
        this.logicas = logicas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Dentro de la transaccion de quien llama. */
    int pagar(DSLContext dsl, UUID grupoId, List<UUID> sinNuevaEntrega, ContextoSesion ctx) {
        // Sin candado todavia: solo para saber que billeteras tomar. Se vuelve a leer con las billeteras tomadas.
        var previstos = repartos.pendientes(dsl, grupoId);
        if (previstos.isEmpty()) {
            return 0;
        }
        Moneda moneda = previstos.get(0).monto().moneda();
        UUID delGrupo = billeteraDelGrupo(dsl, grupoId, moneda);
        // Todas las billeteras, en orden de identificador, y despues el asiento: como el aporte y el reembolso.
        Stream.concat(Stream.of(delGrupo), previstos.stream().flatMap(p -> billeteraDe(dsl, p).stream()))
                .distinct()
                .sorted()
                .forEach(id -> cuentas.bloquear(dsl, id));

        Dinero queda = repartible(dsl, grupoId, delGrupo, sinNuevaEntrega, moneda);
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        boolean alcanza = true;
        int pagados = 0;
        for (PagoDeReparto p : repartos.tomarPendientes(dsl, grupoId)) {
            alcanza = alcanza && !p.monto().esMayorQue(queda);
            var destino = billeteraDe(dsl, p);
            if (!alcanza) {
                repartos.espera(dsl, p.id(), Espera.SIN_PLATA_EN_EL_GRUPO);
                continue;
            }
            queda = queda.menos(p.monto());
            if (destino.isEmpty()) {
                repartos.espera(dsl, p.id(), Espera.SIN_BILLETERA);
                continue;
            }
            mover(dsl, p, delGrupo, destino.get(), ctx, ahora);
            pagados++;
        }
        return pagados;
    }

    private void mover(
            DSLContext dsl, PagoDeReparto p, UUID delGrupo, UUID destino, ContextoSesion ctx, OffsetDateTime ahora) {
        boolean bolsa = p.tipo() == Tipo.COMPLETA_BOLSA;
        String glosa = bolsa ? "Lo que faltaba de tu bolsa" : "Lo que aportaste al grupo del que te retiraste";
        UUID transaccionId = UUID.randomUUID();
        BigDecimal monto = p.monto().monto();
        Moneda moneda = p.monto().moneda();
        var asiento = cu24.ejecutar(
                dsl,
                new EntradaAsiento(
                        OrigenAsiento.BILLETERA,
                        transaccionId,
                        List.of(
                                new Partida(
                                        codigo(ConsumoDeAportes.SALDO_GRUPOS, moneda), monto, BigDecimal.ZERO, moneda),
                                new Partida(
                                        codigo(ConsumoDeAportes.SALDO_USUARIOS, moneda),
                                        BigDecimal.ZERO,
                                        monto,
                                        moneda)),
                        (bolsa ? "Completa la bolsa de la entrega " : "Devuelve lo aportado, retiro ")
                                + p.referenciaId(),
                        Optional.of(p.grupoId())),
                ctx);
        libro.registrarVinculada(
                dsl,
                transaccionId,
                bolsa ? "ENTREGA_DE_FONDO" : "DEVOLUCION",
                "AJUSTE",
                p.id(),
                "API",
                p.monto(),
                "reparto-del-cierre:" + p.id(),
                Optional.empty(),
                List.of(Pata.debito(delGrupo, p.monto(), glosa), Pata.credito(destino, p.monto(), glosa)),
                new Vinculos(Optional.of(p.grupoId()), Optional.of(asiento.asientoId())),
                ahora);
        repartos.pagado(dsl, p.id(), transaccionId, ahora);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.reparto_pagado",
                        "reparto_del_cierre",
                        p.id(),
                        Map.of(
                                "grupoId", p.grupoId().toString(),
                                "tipo", p.tipo().name(),
                                "referenciaId", p.referenciaId().toString(),
                                "usuarioId", p.usuarioId().toString(),
                                "transaccionId", transaccionId.toString(),
                                "monto", p.monto().monto().toPlainString(),
                                "moneda", moneda.name()),
                        UUID.fromString(ctx.traza().id())));
    }

    /** La del grupo y las de esas personas, en orden de identificador: el mismo orden que el aporte y el reembolso. */
    void tomarBilleteras(DSLContext dsl, UUID grupoId, Moneda moneda, List<UUID> usuarios) {
        Stream.concat(
                        Stream.of(billeteraDelGrupo(dsl, grupoId, moneda)),
                        usuarios.stream().flatMap(u -> billeteras.cuentaOperativaDe(dsl, u, moneda).stream()))
                .distinct()
                .sorted()
                .forEach(id -> cuentas.bloquear(dsl, id));
    }

    /** Lo que hay en la billetera del grupo que no es de nadie: ni recargo de quien espero, ni una entrega devuelta, ni un pago anotado (R-BIL-52). */
    Dinero sinDueno(DSLContext dsl, UUID grupoId, List<UUID> sinNuevaEntrega, Moneda moneda) {
        UUID delGrupo = billeteraDelGrupo(dsl, grupoId, moneda);
        Dinero queda = repartible(dsl, grupoId, delGrupo, sinNuevaEntrega, moneda);
        for (PagoDeReparto p : repartos.pendientes(dsl, grupoId)) {
            queda = queda.menos(p.monto());
        }
        return queda.esNegativo() ? Dinero.cero(moneda) : queda;
    }

    /** Lo que hay en la billetera del grupo sin lo que ya es de alguien por otra via: tampoco lo que se va a pagar de nuevo. */
    private Dinero repartible(
            DSLContext dsl, UUID grupoId, UUID delGrupo, List<UUID> sinNuevaEntrega, Moneda moneda) {
        return cuentas.ver(dsl, delGrupo)
                .orElseThrow()
                .disponible()
                .menos(Dinero.de(repartos.deQuienEspero(dsl, grupoId, delGrupo), moneda))
                .menos(Dinero.de(repartos.devueltoSinPagar(dsl, grupoId, delGrupo, sinNuevaEntrega), moneda));
    }

    UUID billeteraDelGrupo(DSLContext dsl, UUID grupoId, Moneda moneda) {
        return destinos.cuentaDeGrupoEn(dsl, grupoId, moneda.name())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(12, 2),
                        "El grupo no tiene billetera en " + moneda + ".",
                        Map.of("grupoId", grupoId.toString())));
    }

    private Optional<UUID> billeteraDe(DSLContext dsl, PagoDeReparto p) {
        return billeteras.cuentaOperativaDe(dsl, p.usuarioId(), p.monto().moneda());
    }

    private String codigo(String cuentaLogica, Moneda moneda) {
        return logicas.codigoDe(cuentaLogica, moneda)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(24, 2),
                        "La cuenta logica «%s» no tiene codigo en el plan de cuentas para %s."
                                .formatted(cuentaLogica, moneda),
                        Map.of("cuentaLogica", cuentaLogica, "moneda", moneda.name())));
    }
}
