package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Extracto;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoDelLibroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-15 · Arma el extracto desde el libro y decide si se puede emitir. Lo usan la pantalla y la descarga: las dos dicen lo
 * mismo.
 *
 * <p>Tres cosas tienen que coincidir: el saldo inicial mas los movimientos da el final, todo el libro da el saldo que la
 * persona ve en la app, y nada contradice al cierre sellado del ultimo dia. El cierre se mira si existe, pero no se exige: lo
 * corre una persona, y un dia sin cerrar no puede dejar a nadie sin su extracto (ADR-097).
 */
@Component
public class ArmarExtracto {

    private static final CodigoError SIN_PERMISO = CodigoError.de(15, 3);
    private static final CodigoError RANGO_INVALIDO = CodigoError.de(15, 4);
    private static final CodigoError DEMASIADO_LARGO = CodigoError.de(15, 5);
    private static final CodigoError TODAVIA_SIN_CUENTA = CodigoError.de(15, 10);
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    static final int SEGUNDOS_DE_LECTURA = 20;

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final ExtractoDelLibroRepositorio libro;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int maximoDeDias;
    private final int maximoDeMovimientos;

    public ArmarExtracto(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            ExtractoDelLibroRepositorio libro,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.extracto.maximo-de-dias}") int maximoDeDias,
            @Value("${aportaya.extracto.maximo-de-movimientos}") int maximoDeMovimientos) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.libro = libro;
        this.outbox = outbox;
        this.reloj = reloj;
        this.maximoDeDias = maximoDeDias;
        this.maximoDeMovimientos = maximoDeMovimientos;
    }

    /**
     * Una sola foto de la base para todo: un pago que entra entre dos lecturas haria descuadrar un extracto que esta bien.
     *
     * <p>El descuadre se devuelve y no se lanza: lanzar revierte la transaccion y con ella el aviso que lo deja registrado.
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ, timeout = SEGUNDOS_DE_LECTURA)
    public Armado armar(UUID cuentaId, LocalDate desde, LocalDate hasta, boolean delegado, ContextoSesion ctx) {
        LocalDate hoy = reloj.hoy();
        validarRango(desde, hasta, hoy);
        return datos.conContexto(ctx, dsl -> {
            // La inexistente y la ajena responden igual: no se confirma que la cuenta de otro existe. Las de un grupo o
            // del sistema no tienen a quien entregarle un extracto.
            var cuenta = cuentas.ver(dsl, cuentaId)
                    .filter(c -> c.usuarioId() != null)
                    .filter(c -> c.usuarioId().equals(ctx.usuarioId()) || delegado)
                    .orElseThrow(() ->
                            new ErrorDeNegocio(SIN_PERMISO, "No hay permiso para emitir el extracto de esa cuenta."));

            LocalDate apertura = libro.apertura(dsl, cuentaId);
            if (hasta.isBefore(apertura)) {
                throw todaviaSinCuenta(cuenta.usuarioId().equals(ctx.usuarioId()), apertura);
            }

            var inicio = comienzoDe(desde);
            var asentados = libro.entre(
                    dsl, cuentaId, inicio, comienzoDe(hasta.plusDays(1)), cuenta.moneda(), maximoDeMovimientos + 1);
            if (asentados.size() > maximoDeMovimientos) {
                throw new ErrorDeNegocio(
                        DEMASIADO_LARGO, "El período tiene demasiados movimientos: pedilo en partes más cortas.");
            }
            var extracto = Extracto.componer(
                    desde, hasta, libro.saldoAntesDe(dsl, cuentaId, inicio, cuenta.moneda()), asentados);

            var guardada = libro.cuenta(dsl, cuentaId, cuenta.moneda());
            Dinero segunElLibro = cuenta.disponible().mas(cuenta.retenido());
            boolean llegaAHoy = hasta.equals(hoy);
            boolean cierraConLaApp = segunElLibro.equals(guardada.total())
                    && (!llegaAHoy || extracto.saldoFinal().equals(guardada.total()));
            Optional<Dinero> contradiccion = cierraConLaApp
                    ? libro.cierreQueContradice(dsl, cuentaId, hasta, cuenta.moneda())
                    : Optional.of(guardada.total());
            contradiccion.ifPresent(otro -> avisarDescuadre(dsl, cuentaId, hasta, otro, segunElLibro, ctx));
            return new Armado(
                    cuentaId,
                    cuenta.usuarioId(),
                    guardada.enmascarada(),
                    extracto,
                    llegaAHoy
                            ? Optional.of(new SaldoDeHoy(guardada.disponible(), guardada.retenido()))
                            : Optional.empty(),
                    libro.hayDiasSinCerrar(dsl, cuentaId, apertura, desde, hasta),
                    desde.isBefore(apertura) ? Optional.of(apertura) : Optional.empty(),
                    contradiccion);
        });
    }

    private void avisarDescuadre(
            org.jooq.DSLContext dsl,
            UUID cuentaId,
            LocalDate hasta,
            Dinero segunLaReferencia,
            Dinero segunElLibro,
            ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.extracto_descuadrado",
                        "saldo_diario_billetera",
                        cuentaId,
                        Map.of(
                                "fecha", hasta.toString(),
                                "segunElCierre", segunLaReferencia.toString(),
                                "segunElLibro", segunElLibro.toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    /** El dia se le dice solo a su dueño: este rechazo no deja rastro, y a un operador no se le cuenta nada sin rastro. */
    private static ErrorDeNegocio todaviaSinCuenta(boolean propia, LocalDate apertura) {
        return propia
                ? new ErrorDeNegocio(
                        TODAVIA_SIN_CUENTA,
                        "Todavía no tenías cuenta en esas fechas. La abriste el " + DIA.format(apertura) + ".",
                        Map.of("abiertaEl", apertura.toString()))
                : new ErrorDeNegocio(TODAVIA_SIN_CUENTA, "La cuenta todavía no existía en esas fechas.");
    }

    private void validarRango(LocalDate desde, LocalDate hasta, LocalDate hoy) {
        if (desde.isAfter(hasta)) {
            throw new ErrorDeNegocio(RANGO_INVALIDO, "La fecha de inicio es posterior a la de fin.");
        }
        if (hasta.isAfter(hoy)) {
            throw new ErrorDeNegocio(RANGO_INVALIDO, "El extracto llega, como mucho, hasta hoy.");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) >= maximoDeDias) {
            throw new ErrorDeNegocio(
                    RANGO_INVALIDO, "El extracto cubre, como mucho, " + maximoDeDias + " días: pedilo en partes.");
        }
    }

    /** El dia empieza a medianoche de La Paz: un pago de las 23:59 es de ese dia y no del siguiente. */
    private static OffsetDateTime comienzoDe(LocalDate dia) {
        return dia.atStartOfDay(Reloj.ZONA).toOffsetDateTime();
    }

    /**
     * @param saldoDeHoy solo si el periodo llega a hoy: de un dia pasado no se sabe cuanto estaba retenido
     * @param diasSinCerrar si Contabilidad todavia no cerro algun dia del periodo: se emite igual y el documento lo dice
     * @param abiertaEnElPeriodo el dia en que se abrio la cuenta, si el periodo pedido empieza antes
     * @param contradiccion el saldo que no coincide con el libro; si hay uno, el extracto no se emite
     */
    public record Armado(
            UUID cuentaId,
            UUID titularId,
            String cuentaEnmascarada,
            Extracto extracto,
            Optional<SaldoDeHoy> saldoDeHoy,
            boolean diasSinCerrar,
            Optional<LocalDate> abiertaEnElPeriodo,
            Optional<Dinero> contradiccion) {}

    public record SaldoDeHoy(Dinero disponible, Dinero retenido) {}
}
