package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CapitalInvertidoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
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
 * CU-12 · Acreditar un rescate de inversion: de la custodia de inversion a la billetera del titular.
 *
 * <p>Es una transferencia entre dos bolsillos del mismo sistema —la plata vuelve a casa— y por eso
 * vive junto a CU-12: el total del sistema no cambia. Lo que la distingue es QUIEN la puede pedir:
 * acreditar es confirmar que la plata volvio, y eso no lo hace el titular que la espera (91.3). La
 * ruta exige la identidad de servicio {@code SERVICIO_INVERSIONES}; sin esa barrera cualquier titular podria
 * acreditarse importes.
 *
 * <p>Idempotente por clave (R-BIL-06) y por hecho: un rescate se acredita una sola vez aunque llegue
 * con otra clave (R-BIL-24). La custodia no puede quedar en negativo: la base lo rechaza
 * ({@code ck_cuenta_saldo_no_negativo}) y aca se adelanta con {@code AP-CU12-01}.
 *
 * <p>Solo devuelve CAPITAL, y el de la orden que se rescata (R-BIL-39): la custodia es una cuenta comun y su total es de todos.
 * El rendimiento no sale por aca: no hay todavia un movimiento que registre que el aliado lo entrego (ADR-094).
 */
@Service
public class CU12AcreditarRescate {

    private static final String ORIGEN = "RESCATE_INVERSION";

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentasDeSistemaRepositorio sistema;
    private final CapitalInvertidoRepositorio capitales;
    private final LibroDeBilletera libro;
    private final AsientoEspejoDeSalida asientos;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU12AcreditarRescate(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            CuentasDeSistemaRepositorio sistema,
            CapitalInvertidoRepositorio capitales,
            LibroDeBilletera libro,
            AsientoEspejoDeSalida asientos,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.sistema = sistema;
        this.capitales = capitales;
        this.libro = libro;
        this.asientos = asientos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public SalidaRescate ejecutar(EntradaRescate e, ContextoSesion llamador) {
        // Solo el servicio de inversiones: acreditar es confirmar que la plata volvio (91.3), no algo que
        // pida el titular que la espera. La ruta lo exige y aca se exige de nuevo.
        ReglasDeEjecucion.exigirServicio(llamador, ReglasDeEjecucion.SERVICIO_INVERSIONES, CodigoError.de(12, 8));
        ContextoSesion ctx = ReglasDeEjecucion.comoOperacion(llamador);
        return datos.conContexto(ctx, dsl -> {
            Optional<UUID> quien = Optional.empty();
            libro.bloquearIdempotencia(dsl, quien, ORIGEN, e.claveIdempotencia());
            // El hecho tambien se serializa: dos pedidos del mismo rescate con claves distintas se turnan.
            libro.bloquearIdempotencia(dsl, Optional.empty(), ORIGEN, "origen:" + e.referenciaRescateId());
            Optional<UUID> previa = libro.porClaveIdempotencia(dsl, quien, ORIGEN, e.claveIdempotencia())
                    .or(() -> libro.porOrigen(dsl, ORIGEN, e.referenciaRescateId()));
            if (previa.isPresent()) {
                return repetida(dsl, previa.get(), e);
            }

            // El destino es la billetera de OTRA persona: se lee con el rol de sistema, sin exponer la fila.
            Cuenta destino = Datos.comoSistema(dsl, () -> cuentas.ver(dsl, e.cuentaBilleteraId()))
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(12, 2), "Esa billetera no existe."));
            if (!destino.operativa()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 3), "La billetera de destino esta " + destino.estado() + ".");
            }
            if (destino.usuarioId() == null) {
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 2), "Un rescate se acredita a la billetera de una persona.");
            }
            if (destino.moneda() != e.monto().moneda()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 2),
                        "La billetera es en " + destino.moneda() + " y el rescate en "
                                + e.monto().moneda() + ".");
            }
            UUID custodia = sistema.custodiaDeInversion(dsl, destino.moneda())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(12, 7),
                            "No hay una custodia de inversion activa en " + destino.moneda() + "."));

            // Bloqueo en orden de identificador: un rescate y un debito del mismo titular se turnan.
            List<UUID> orden = List.of(custodia, destino.id()).stream().sorted().toList();
            Datos.comoSistema(dsl, () -> {
                orden.forEach(id -> cuentas.bloquear(dsl, id));
                return null;
            });
            // Con la custodia ya bloqueada, lo que queda de esta orden no cambia hasta el commit.
            UUID ordenInversionId = exigirCapitalPropio(dsl, e, destino);
            Cuenta enCustodia =
                    Datos.comoSistema(dsl, () -> cuentas.ver(dsl, custodia)).orElseThrow();
            if (e.monto().esMayorQue(enCustodia.disponible())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 1),
                        "La custodia de inversion no cubre el rescate: quedan " + enCustodia.disponible() + ".");
            }

            var patas = List.of(
                    Pata.debito(custodia, e.monto(), "Rescate de inversion"),
                    Pata.credito(destino.id(), e.monto(), "Rescate de inversion"));
            UUID transaccionId = UUID.randomUUID();
            // La custodia de inversion todavia no declara su cuenta del plan (la define Contabilidad, ADR-094). El
            // rescate sigue
            // igual, porque es el capital de la persona: se mueve sin asiento y el control lo informa (CU-192).
            Optional<UUID> asiento = cuentas.cuentaContableDe(dsl, custodia)
                    .map(declarada -> Datos.comoSistema(
                            dsl,
                            () -> asientos.asentar(
                                    dsl,
                                    transaccionId,
                                    destino.id(),
                                    patas,
                                    "Rescate de inversion " + e.referenciaRescateId(),
                                    ctx)));
            libro.registrarVinculada(
                    dsl,
                    transaccionId,
                    ORIGEN,
                    ORIGEN,
                    e.referenciaRescateId(),
                    ctx.esSistema() ? "BATCH" : "API",
                    e.monto(),
                    e.claveIdempotencia(),
                    quien,
                    patas,
                    new Vinculos(Optional.empty(), asiento, Optional.of(ordenInversionId), Optional.empty()),
                    reloj.ahora().atOffset(ZoneOffset.UTC));

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.rescate_acreditado",
                            "transaccion_billetera",
                            transaccionId,
                            Map.of(
                                    "cuentaBilleteraId", destino.id().toString(),
                                    "rescateId", e.referenciaRescateId().toString(),
                                    "monto", e.monto().toString(),
                                    "moneda", e.monto().moneda().name(),
                                    "servicio", llamador.rol()),
                            UUID.fromString(ctx.traza().id())));
            return salida(dsl, transaccionId, destino.id(), false);
        });
    }

    /** El rescate sale de una inversion de la misma persona y no pasa de lo que queda de su capital (R-BIL-39). */
    private UUID exigirCapitalPropio(DSLContext dsl, EntradaRescate e, Cuenta destino) {
        var capital = e.ordenInversionId()
                .flatMap(orden -> capitales.de(dsl, orden, e.monto().moneda()))
                .filter(c -> destino.usuarioId().equals(c.titularId()))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(12, 17), "Ese rescate no dice de que inversion de esa persona sale."));
        if (e.monto().esMayorQue(capital.queda())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(12, 18),
                    "El rescate pasa el capital que queda de esa inversion.",
                    Map.of(
                            "queda", capital.queda().toString(),
                            "pedido", e.monto().toString()));
        }
        return e.ordenInversionId().orElseThrow();
    }

    /** Mismo rescate, mismo importe y misma billetera: devuelve el comprobante. Otra cosa: la clave es de otra operacion. */
    private SalidaRescate repetida(DSLContext dsl, UUID transaccionId, EntradaRescate e) {
        var previa = libro.resumen(dsl, transaccionId).orElseThrow();
        boolean mismo = previa.origenId().equals(e.referenciaRescateId())
                && previa.monto().equals(e.monto())
                && libro.tocaLaCuenta(dsl, transaccionId, e.cuentaBilleteraId(), "CREDITO");
        if (!mismo) {
            throw new ErrorDeNegocio(CodigoError.de(12, 6), "La clave de idempotencia ya identifica otro rescate.");
        }
        return salida(dsl, transaccionId, e.cuentaBilleteraId(), true);
    }

    private SalidaRescate salida(DSLContext dsl, UUID transaccionId, UUID cuentaId, boolean repetida) {
        Cuenta despues =
                Datos.comoSistema(dsl, () -> cuentas.ver(dsl, cuentaId)).orElseThrow();
        return new SalidaRescate(transaccionId, despues.disponible(), repetida);
    }

    public record EntradaRescate(
            String claveIdempotencia,
            UUID cuentaBilleteraId,
            Dinero monto,
            UUID referenciaRescateId,
            Optional<UUID> ordenInversionId) {}

    public record SalidaRescate(UUID transaccionId, Dinero saldoDespues, boolean repetida) {}
}
