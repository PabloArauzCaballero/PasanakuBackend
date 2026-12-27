package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites.EntradaLimites;
import bo.aportaya.nucleofinanciero.dominio.MotivoSinAcreditar;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Suma al saldo una recarga que el banco cobro: asiento, libro, topes y aviso, en la transaccion de quien llama. Los topes y la
 * fecha del movimiento son los del dia en que la persona pago; el asiento lleva la fecha de hoy, porque ese dia puede estar cerrado.
 */
@Component
public class AbonoDeRecarga {

    static final String CONCEPTO = "RECARGA";
    private static final Set<String> CERRADAS = Set.of("CERRADA", "EN_CIERRE");

    /** @param clave identifica el cobro: el mismo no se abona dos veces */
    record Abono(UUID cuentaId, UUID usuarioId, UUID ordenId, Dinero monto, String clave, OffsetDateTime pagadaEn) {}

    record Abonado(UUID transaccionId, UUID asientoId) {}

    private final LibroDeBilletera libro;
    private final AsientoEspejoDeRecarga espejo;
    private final CU40EvaluarLimites limites;
    private final Outbox outbox;
    private final Reloj reloj;
    private final UUID cuentaPuenteDeCustodia;

    public AbonoDeRecarga(
            LibroDeBilletera libro,
            AsientoEspejoDeRecarga espejo,
            CU40EvaluarLimites limites,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.custodia.cuenta-puente}") UUID cuentaPuenteDeCustodia) {
        this.libro = libro;
        this.espejo = espejo;
        this.limites = limites;
        this.outbox = outbox;
        this.reloj = reloj;
        this.cuentaPuenteDeCustodia = cuentaPuenteDeCustodia;
    }

    /** Lo que impediria sumar ese importe, sin escribir ni lanzar. Vacio: se puede. */
    Optional<MotivoSinAcreditar> impedimento(
            DSLContext dsl, Cuenta cuenta, Dinero monto, OffsetDateTime pagadaEn, ContextoSesion ctx) {
        if (CERRADAS.contains(cuenta.estado())) {
            return Optional.of(MotivoSinAcreditar.BILLETERA_NO_OPERATIVA);
        }
        if (!espejo.tieneCuenta(monto.moneda())) {
            return Optional.of(MotivoSinAcreditar.SIN_CUENTA_CONTABLE);
        }
        return limites.cabeDentroDe(dsl, new EntradaLimites(cuenta.id(), CONCEPTO, monto), ctx, pagadaEn.toInstant())
                ? Optional.empty()
                : Optional.of(MotivoSinAcreditar.LIMITE_SUPERADO);
    }

    /** Lanza si supera un tope: nada queda escrito. */
    Abonado abonar(DSLContext dsl, Abono a, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var aplicados = limites.exigirDentroDe(
                dsl,
                new EntradaLimites(a.cuentaId(), CONCEPTO, a.monto()),
                ctx,
                a.pagadaEn().toInstant());

        // El asiento espejo PRIMERO (apunta a la transaccion que va a existir) y la transaccion nace ya
        // enlazada: el libro es append-only, enlazarlos despues exigiria un UPDATE (regla 91.1.3).
        UUID transaccionId = UUID.randomUUID();
        UUID asientoId = espejo.asentar(dsl, cuentaPuenteDeCustodia, a.ordenId(), transaccionId, a.monto(), ctx);
        libro.registrarVinculada(
                dsl,
                transaccionId,
                "RECARGA",
                "ORDEN_RECARGA",
                a.ordenId(),
                "API",
                a.monto(),
                a.clave(),
                // El actor Sistema es un proceso, no una fila de identidad.usuario (FK): sin autor humano.
                ctx.esSistema() ? Optional.empty() : Optional.of(ctx.usuarioId()),
                List.of(
                        Pata.debito(cuentaPuenteDeCustodia, a.monto(), "Ingreso desde custodia"),
                        Pata.credito(a.cuentaId(), a.monto(), "Recarga acreditada")),
                new Vinculos(Optional.empty(), Optional.of(asientoId)).conFecha(a.pagadaEn()),
                ahora);
        limites.acumularDentroDe(dsl, a.cuentaId(), aplicados, a.monto());

        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.recarga_acreditada",
                        "orden_recarga",
                        a.ordenId(),
                        Map.of(
                                "cuentaBilleteraId", a.cuentaId().toString(),
                                "usuarioId", a.usuarioId().toString(),
                                "transaccionId", transaccionId.toString(),
                                "asientoId", asientoId.toString(),
                                "monto", a.monto().toString(),
                                "moneda", a.monto().moneda().name()),
                        UUID.fromString(ctx.traza().id())));
        return new Abonado(transaccionId, asientoId);
    }

    /** El asiento de lo que entro y no se pudo sumar. Vacio: esa moneda no tiene la cuenta. */
    Optional<UUID> asentarPorAplicar(DSLContext dsl, UUID ordenId, UUID registroId, Dinero monto, ContextoSesion ctx) {
        return espejo.asentarPorAplicar(dsl, cuentaPuenteDeCustodia, ordenId, registroId, monto, ctx);
    }

    /** La persona pago y todavia no lo ve en su saldo: se le dice, para que no pague otra vez. */
    void avisarSinAcreditar(DSLContext dsl, Cuenta cuenta, UUID ordenId, UUID registroId, Dinero monto, UUID traza) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.recarga_sin_acreditar",
                        "recarga_sin_acreditar",
                        registroId,
                        Map.of(
                                "ordenId", ordenId.toString(),
                                "cuentaBilleteraId", cuenta.id().toString(),
                                "usuarioId", cuenta.usuarioId().toString(),
                                "monto", monto.toString(),
                                "moneda", monto.moneda().name()),
                        traza));
    }

    void deshacerPorAplicar(DSLContext dsl, UUID asientoId, String motivo, ContextoSesion ctx) {
        espejo.deshacer(dsl, asientoId, motivo, ctx);
    }
}
