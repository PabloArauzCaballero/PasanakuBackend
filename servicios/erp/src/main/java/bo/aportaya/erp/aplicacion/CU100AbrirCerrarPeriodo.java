package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.CierresDelEjercicioRepositorio;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-100 · Abrir y cerrar el periodo contable.
 *
 * <p>**En un periodo cerrado no se asienta nada** (R-CTB-01). Es lo que hace que un
 * balance publicado siga diciendo lo mismo dentro de un año: sin esa puerta, cualquiera
 * podria agregar un asiento con fecha vieja y cambiar un estado financiero ya entregado.
 *
 * <p>Y **si no cuadra, no es un cierre**. El cierre guarda el debe y el haber del
 * momento, y {@code ck_cierre_periodo_cuadrado} los exige iguales. Cerrar con
 * diferencia seria firmar que las cuentas estan bien cuando no lo estan.
 */
@Service
public class CU100AbrirCerrarPeriodo {

    private final Datos datos;
    private final PeriodoRepositorio periodos;
    private final CierresDelEjercicioRepositorio cierres = new CierresDelEjercicioRepositorio();
    private final LibroContable libro;
    private final Outbox outbox;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;
    private final SelloDelPeriodo sello;

    public CU100AbrirCerrarPeriodo(
            Datos datos,
            PeriodoRepositorio periodos,
            LibroContable libro,
            Outbox outbox,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.periodos = periodos;
        this.libro = libro;
        this.outbox = outbox;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
        this.sello = new SelloDelPeriodo(periodos, outbox, reloj);
    }

    /** Abre los doce periodos del ejercicio de una vez: un calendario a medias se olvida. */
    @Transactional
    public SalidaEjercicio abrirEjercicio(int anio, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (periodos.ejercicio(dsl, anio).isPresent()) {
                throw new ErrorDeNegocio(CodigoError.de(100, 1), "El ejercicio " + anio + " ya esta abierto.");
            }
            UUID ejercicioId = periodos.abrirEjercicio(dsl, anio, LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31));

            for (int mes = 1; mes <= 12; mes++) {
                YearMonth ym = YearMonth.of(anio, mes);
                periodos.abrirPeriodo(dsl, ejercicioId, mes, ym.atDay(1), ym.atEndOfMonth());
            }

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.ejercicio_abierto",
                            "ejercicio_fiscal",
                            ejercicioId,
                            Map.of("anio", Integer.toString(anio), "periodos", "12"),
                            UUID.fromString(ctx.traza().id())));
            return new SalidaEjercicio(ejercicioId, anio, 12);
        });
    }

    /**
     * Cierra el periodo con el debe y el haber del libro, en tres pasos (R-CTB-17):
     *
     * <ol>
     *   <li>toma el mes: queda EN_CIERRE y ya no recibe asientos;
     *   <li>le pide los totales al libro, que es de {@code nucleo-financiero}, FUERA de toda transaccion (invariante 6);
     *   <li>sella esos totales y lo cierra.
     * </ol>
     *
     * <p>Leer antes de tomar el mes dejaria en el un asiento que el total sellado no cuenta. Si el libro no responde, no
     * cuadra o tiene mas de una moneda, el mes vuelve a ABIERTO y no se sella nada.
     */
    public SalidaCierre cerrarPeriodo(EntradaCierre entrada, ContextoSesion ctx) {
        UUID intento = UUID.randomUUID();
        transaccion.executeWithoutResult(estado -> datos.conContexto(
                ctx,
                dsl -> sello.tomar(
                        dsl,
                        periodos.periodoPorId(dsl, entrada.periodoId())
                                .orElseThrow(
                                        () -> new ErrorDeNegocio(CodigoError.de(100, 1), "Ese periodo no existe.")),
                        intento,
                        reloj.hoy())));
        try {
            var totales = TotalesDelLibro.de(libro, entrada.periodoId());
            return transaccion.execute(
                    estado -> datos.conContexto(ctx, dsl -> sello.sellar(dsl, entrada, intento, totales, ctx)));
        } catch (RuntimeException causa) {
            soltar(entrada.periodoId(), intento, ctx, causa);
            throw NotasSinAsentar.traducir(SaldosDistintosDelMayor.traducir(AsientosSinPeriodo.traducir(causa)));
        }
    }

    /** Si ni siquiera se puede soltar, el mes queda EN_CIERRE: cerrado para asientos y listo para volver a intentar. */
    private void soltar(UUID periodoId, UUID intento, ContextoSesion ctx, RuntimeException causa) {
        try {
            transaccion.executeWithoutResult(estado -> datos.conContexto(ctx, dsl -> {
                sello.soltar(dsl, periodoId, intento);
                return null;
            }));
        } catch (RuntimeException alSoltar) {
            causa.addSuppressed(alSoltar);
        }
    }

    /**
     * **No hay reapertura de periodos, y no es un olvido.**
     *
     * <p>{@code cierre_periodo_contable} es append-only (R-AUD-01) y tiene un unico por
     * {@code periodo_contable_id}: la constancia del cierre no se puede reescribir ni
     * duplicar. Reabrir el periodo dejaria su estado en ABIERTO con una constancia que
     * dice otra cosa, y el segundo cierre seria imposible — el periodo quedaria en un
     * estado del que no puede salir.
     *
     * <p>Corregir un mes cerrado se hace como se corrige todo en contabilidad: con un
     * asiento en el periodo siguiente. Queda declarado como hueco en
     * {@code docs/planes/informes/carril-3D-erp.md}.
     */
    public record EntradaCierre(UUID periodoId, String observaciones) {}

    public record SalidaEjercicio(UUID ejercicioId, int anio, int periodosAbiertos) {}

    public record SalidaCierre(
            UUID cierreId,
            UUID periodoId,
            java.math.BigDecimal totalDebe,
            java.math.BigDecimal totalHaber,
            boolean cuadrado,
            OffsetDateTime cerradoEn) {}

    /**
     * Los ejercicios con sus periodos, del mas reciente al mas antiguo (backoffice carril A · H4):
     * lo que la pantalla necesita para elegir un periodo real en vez de uno de demostracion.
     */
    @Transactional(readOnly = true)
    public PaginaDeEjercicios ejercicios(Optional<Integer> antesDeAnio, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var ejercicios = periodos.ejercicios(dsl, antesDeAnio, limite);
            var porEjercicio = periodos
                    .periodosDe(dsl, ejercicios.stream().map(e -> e.id()).toList())
                    .stream()
                    .collect(Collectors.groupingBy(PeriodoRepositorio.Periodo::ejercicioId));
            var items = ejercicios.stream()
                    .map(e -> new EjercicioConPeriodos(
                            e.id(),
                            e.anio(),
                            e.estado(),
                            e.desde(),
                            e.hasta(),
                            porEjercicio.getOrDefault(e.id(), List.of()).stream()
                                    .map(p -> periodo(p, e.anio()))
                                    .toList()))
                    .toList();
            // Pagina llena => puede haber mas anios atras. Pagina corta => se termino.
            Optional<Integer> proximo = items.size() == limite
                    ? Optional.of(items.get(items.size() - 1).anio())
                    : Optional.empty();
            return new PaginaDeEjercicios(items, proximo);
        });
    }

    /**
     * El periodo que contiene hoy en America/La_Paz, con su estado aunque este CERRADO. Si ninguno
     * lo contiene, AP-CU100-04: elegir "el mas cercano" seria inventar donde aterriza Contabilidad.
     */
    @Transactional(readOnly = true)
    public PeriodoVigente vigente(ContextoSesion ctx) {
        LocalDate hoy = reloj.hoy();
        return datos.conContexto(ctx, dsl -> periodos.periodoDeLaFecha(dsl, hoy)
                .map(p -> periodo(
                        p, periodos.anioDelEjercicio(dsl, p.ejercicioId()).orElseThrow()))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(100, 4), "Ningun periodo contable contiene la fecha de hoy (" + hoy + ").")));
    }

    private static PeriodoVigente periodo(PeriodoRepositorio.Periodo p, int anio) {
        return new PeriodoVigente(p.id(), p.ejercicioId(), anio, p.mes(), p.estado(), p.desde(), p.hasta());
    }

    public record PeriodoVigente(
            UUID periodoId, UUID ejercicioId, int anio, int mes, String estado, LocalDate desde, LocalDate hasta) {}

    public record EjercicioConPeriodos(
            UUID ejercicioId,
            int anio,
            String estado,
            LocalDate desde,
            LocalDate hasta,
            List<PeriodoVigente> periodos) {}

    public record PaginaDeEjercicios(List<EjercicioConPeriodos> items, Optional<Integer> proximoAntesDeAnio) {}

    /**
     * Los periodos de un ejercicio con su cierre (backoffice carril A · H7). Los totales son los
     * sellados en el cierre: un periodo abierto los trae vacios, no calculados en vivo.
     */
    @Transactional(readOnly = true)
    public PeriodosDelEjercicio periodosDelEjercicio(UUID ejercicioId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var ejercicio = cierres.ejercicio(dsl, ejercicioId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(100, 5), "Ese ejercicio fiscal no existe."));
            var filas = cierres.periodos(dsl, ejercicioId).stream()
                    .map(p -> new PeriodoConCierre(
                            p.id(),
                            p.mes(),
                            p.estado(),
                            p.desde(),
                            p.hasta(),
                            Optional.ofNullable(p.cerradoEn()),
                            Optional.ofNullable(p.totalDebe()),
                            Optional.ofNullable(p.totalHaber()),
                            p.facturasSinAprobar(),
                            p.facturasSinSegunda()))
                    .toList();
            return new PeriodosDelEjercicio(ejercicio.id(), ejercicio.anio(), ejercicio.estado(), filas);
        });
    }

    public record PeriodoConCierre(
            UUID periodoId,
            int mes,
            String estado,
            LocalDate desde,
            LocalDate hasta,
            Optional<OffsetDateTime> cerradoEn,
            Optional<java.math.BigDecimal> totalDebe,
            Optional<java.math.BigDecimal> totalHaber,
            int facturasSinAprobar,
            int facturasSinSegunda) {}

    public record PeriodosDelEjercicio(UUID ejercicioId, int anio, String estado, List<PeriodoConCierre> periodos) {}
}
