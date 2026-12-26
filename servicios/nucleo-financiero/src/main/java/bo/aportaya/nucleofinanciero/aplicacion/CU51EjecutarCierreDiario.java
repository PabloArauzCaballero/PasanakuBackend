package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.SelloDelDia;
import bo.aportaya.nucleofinanciero.infraestructura.CierreDiarioRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ConciliacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-51 · Ejecutar el cierre diario.
 *
 * <p>**Vive en nucleo-financiero y no en aportes**, aunque docs/planes/07 lo asigne al
 * carril 3A: escribe {@code cierre_diario} y lee {@code asiento_contable}, y las dos
 * tablas estan en este esquema. Implementarlo en aportes exigiria escribir un esquema
 * ajeno, que es el invariante 11. Es la misma mudanza que CU-40, por la misma razon, y
 * queda declarada.
 *
 * <p>El conteo de excepciones de conciliacion **llega desde afuera**: esas viven en
 * `aportes` y este servicio no las lee. Quien dispara el cierre las trae resueltas.
 *
 * <p>Cerrar el dia es decir «esto ya no se discute». Por eso no se cierra con
 * problemas abiertos: una excepcion sin resolver o un asiento sin confirmar significan
 * que todavia no se sabe cuanto hay, y firmar un cierre sobre un numero que no se
 * conoce es peor que no cerrar.
 */
@Service
public class CU51EjecutarCierreDiario {

    private final Datos datos;
    private final CierreDiarioRepositorio cierres;
    private final ConciliacionRepositorio conciliaciones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final bo.aportaya.nucleofinanciero.infraestructura.TesoreriaRepositorio tesoreria =
            new bo.aportaya.nucleofinanciero.infraestructura.TesoreriaRepositorio();

    public CU51EjecutarCierreDiario(
            Datos datos,
            CierreDiarioRepositorio cierres,
            ConciliacionRepositorio conciliaciones,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.cierres = cierres;
        this.conciliaciones = conciliaciones;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public SalidaCierre ejecutar(EntradaCierre entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            cierres.esperarTurno(dsl);

            // AP-CU51-04: el dia ya cerrado devuelve lo que hay. No es un error —el
            // planificador reintenta— y reescribir los saldos borraria la foto del
            // dia, que es justamente lo que el cierre existe para conservar.
            var existente = cierres.delDia(dsl, entrada.fecha());
            if (existente.isPresent()) {
                return new SalidaCierre(
                        existente.get().id(), entrada.fecha(), existente.get().cuadrado(), 0, true, null);
            }

            cierres.ultimoCerrado(dsl).ifPresent(ultimo -> exigirQueSeaElSiguiente(entrada.fecha(), ultimo));

            // AP-CU51-03.
            int asientosPendientes = cierres.asientosSinConfirmar(dsl, entrada.fecha());
            if (asientosPendientes > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(51, 3),
                        "Hay " + asientosPendientes + " asiento(s) sin confirmar del " + entrada.fecha()
                                + ": la contabilidad del dia todavia se esta escribiendo.");
            }

            // AP-CU51-01 y AP-CU51-02 llegan resueltos desde afuera.
            boolean cuadrado = entrada.excepcionesAbiertas() == 0 && entrada.custodiaCuadrada();

            UUID cierreId = cierres.registrar(
                    dsl,
                    entrada.fecha(),
                    entrada.totalRecaudado(),
                    entrada.totalConciliado(),
                    entrada.totalExcepciones(),
                    entrada.moneda().map(Moneda::name),
                    entrada.cantidadPagos(),
                    cuadrado,
                    ctx.usuarioId(),
                    ahora);

            // Lo que tenia cada cuenta a la medianoche de La Paz en que termino el dia: es contra lo que se compara el
            // extracto. Un asiento con fecha de ese dia que se registra despues no lo cambia: es del dia en que se
            // registro.
            var fin = comienzoDe(entrada.fecha().plusDays(1));
            for (var saldo : cierres.saldosDelDia(dsl, comienzoDe(entrada.fecha()), fin)) {
                // F1.L1.M13: el sello cubre saldos, moneda y el sello del dia anterior (cadena).
                String anterior = conciliaciones
                        .selloAnterior(dsl, saldo.cuentaId(), entrada.fecha())
                        .orElse(null);
                conciliaciones.cerrarSaldoDelDia(
                        dsl,
                        saldo.cuentaId(),
                        entrada.fecha(),
                        saldo.disponible(),
                        saldo.retenido(),
                        saldo.movimientos(),
                        SelloDelDia.sellar(
                                saldo.cuentaId(),
                                entrada.fecha(),
                                saldo.disponible().moneda().name(),
                                saldo.disponible().monto(),
                                saldo.retenido().monto(),
                                anterior),
                        anterior,
                        ahora);
            }

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            cuadrado
                                    ? "nucleo_financiero.dia_cerrado"
                                    : "nucleo_financiero.dia_cerrado_con_observaciones",
                            "cierre_diario",
                            cierreId,
                            Map.of(
                                    "fecha", entrada.fecha().toString(),
                                    "cuadrado", Boolean.toString(cuadrado),
                                    "excepcionesAbiertas", Integer.toString(entrada.excepcionesAbiertas())),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaCierre(
                    cierreId,
                    entrada.fecha(),
                    cuadrado,
                    entrada.excepcionesAbiertas(),
                    false,
                    cuadrado ? null : motivoDelDescuadre(entrada.excepcionesAbiertas(), entrada.custodiaCuadrada()));
        });
    }

    /** Solo lo que paso: «quedan 0 excepciones» manda a buscar algo que no hay. */
    static String motivoDelDescuadre(int excepciones, boolean custodiaCuadrada) {
        String abiertas = excepciones == 1
                ? "Queda 1 excepción de conciliación abierta"
                : "Quedan " + excepciones + " excepciones de conciliación abiertas";
        if (custodiaCuadrada) {
            return abiertas + ".";
        }
        return excepciones == 0 ? "La custodia no cuadra." : abiertas + " y la custodia no cuadra.";
    }

    /**
     * AP-CU51-09. Los sellos de cada cuenta se encadenan dia a dia: cerrar uno anterior al ultimo cortaria la cadena, y saltear
     * uno lo dejaria sin cerrar para siempre. El primer cierre de todos lo elige quien lo pide.
     */
    private static void exigirQueSeaElSiguiente(LocalDate fecha, LocalDate ultimo) {
        LocalDate siguiente = ultimo.plusDays(1);
        if (!fecha.equals(siguiente)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(51, 9),
                    "Los dias se cierran en orden: el ultimo cerrado es " + ultimo + " y sigue " + siguiente + ".",
                    Map.of("siguiente", siguiente.toString()));
        }
    }

    private static OffsetDateTime comienzoDe(LocalDate dia) {
        return dia.atStartOfDay(Reloj.ZONA).toOffsetDateTime();
    }

    /**
     * El cierre que dispara Contabilidad desde el backoffice (carril A · H8), con el recaudo que ya
     * contesto {@code aportes} FUERA de esta transaccion (invariante 6). Si la custodia cuadro se decide
     * aca, en la misma transaccion que escribe el cierre, desde las conciliaciones de este esquema.
     */
    @Transactional
    public SalidaCierre ejecutarConRecaudo(
            LocalDate fecha,
            java.math.BigDecimal recaudado,
            java.math.BigDecimal conciliado,
            java.math.BigDecimal excepciones,
            Optional<Moneda> moneda,
            int cantidadPagos,
            int excepcionesAbiertas,
            ContextoSesion ctx) {
        boolean custodiaCuadrada = datos.conContexto(ctx, dsl -> tesoreria.custodiaCuadradaDelDia(dsl, fecha));
        return ejecutar(
                new EntradaCierre(
                        fecha,
                        recaudado,
                        conciliado,
                        excepciones,
                        moneda,
                        cantidadPagos,
                        excepcionesAbiertas,
                        custodiaCuadrada),
                ctx);
    }

    /**
     * Recalcula la cadena de sellos de una cuenta y devuelve la fecha del primer dia alterado, si hay uno.
     * Sin ruptura, la foto de cada dia es la que se sello al cerrarlo.
     */
    @Transactional(readOnly = true)
    public Optional<LocalDate> primeraRuptura(UUID cuentaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> SelloDelDia.primeraRuptura(conciliaciones.cadena(dsl, cuentaId))
                .map(SelloDelDia.Eslabon::fecha));
    }

    /**
     * {@code moneda} es la del recaudo del dia (EJEC-7, regla 91.1.2). Vacia solo si no hubo recaudo: un
     * total distinto de cero sin moneda no se puede firmar, y el constructor lo rechaza.
     */
    public record EntradaCierre(
            LocalDate fecha,
            BigDecimal totalRecaudado,
            BigDecimal totalConciliado,
            BigDecimal totalExcepciones,
            Optional<Moneda> moneda,
            int cantidadPagos,
            int excepcionesAbiertas,
            boolean custodiaCuadrada) {

        public EntradaCierre {
            Objects.requireNonNull(moneda, "moneda");
            if (moneda.isEmpty()
                    && (totalRecaudado.signum() != 0
                            || totalConciliado.signum() != 0
                            || totalExcepciones.signum() != 0)) {
                throw new IllegalArgumentException("Un cierre con importes exige su moneda (regla 91.1.2).");
            }
        }
    }

    public record SalidaCierre(
            UUID cierreId,
            LocalDate fecha,
            boolean cuadrado,
            int excepcionesAbiertas,
            boolean yaExistia,
            String motivoDelDescuadre) {}
}
