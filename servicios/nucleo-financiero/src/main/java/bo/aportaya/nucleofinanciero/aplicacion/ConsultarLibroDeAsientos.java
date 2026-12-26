package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Linea;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Situacion;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Total;
import bo.aportaya.nucleofinanciero.dominio.PeriodoDeControl;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Filtro;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Rastro;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-24 y CU-192 · el libro de asientos para Contabilidad y Auditoria. El permiso lo exige la pagina; aca se arma la pagina y se
 * deja el rastro de la lectura (regla 90.2.7) en la misma transaccion.
 */
@Service
public class ConsultarLibroDeAsientos {

    private final Datos datos;
    private final LibroDeAsientosRepositorio libro;
    private final RastroDelLibro rastro;

    public ConsultarLibroDeAsientos(Datos datos, LibroDeAsientosRepositorio libro, RastroDelLibro rastro) {
        this.datos = datos;
        this.libro = libro;
        this.rastro = rastro;
    }

    @Transactional
    public Pagina listar(Consulta q, int limite, String ip, ContextoSesion ctx) {
        var filtro = q.filtro(false);
        return datos.conContexto(
                ctx, dsl -> pagina(dsl, filtro, limite, "Libro de asientos: listado (CU-24)", ip, ctx));
    }

    /** CU-192 · los asientos rotos del periodo, del mas nuevo al mas viejo. */
    @Transactional
    public Pagina queNoCuadran(
            PeriodoDeControl periodo, Optional<Long> antesDeNumero, int limite, String ip, ContextoSesion ctx) {
        var filtro = Consulta.delPeriodo(periodo, antesDeNumero).filtro(true);
        return datos.conContexto(
                ctx, dsl -> pagina(dsl, filtro, limite, "Control contable: asientos que no cuadran (CU-192)", ip, ctx));
    }

    @Transactional
    public AsientoConLineas ver(UUID asientoId, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var asiento = libro.asiento(dsl, asientoId).orElseThrow(() -> new AsientoNoEncontrado(asientoId));
            var motivo = Rastro.lectura("Libro de asientos: asiento " + asientoId + " (CU-24)");
            return completar(dsl, List.of(asiento), motivo, ip, ctx).get(0);
        });
    }

    private Pagina pagina(DSLContext dsl, Filtro filtro, int limite, String motivo, String ip, ContextoSesion ctx) {
        // Uno de mas para saber si hay otra pagina sin contar toda la tabla.
        var filas = libro.asientos(dsl, filtro, limite + 1);
        boolean hayMas = filas.size() > limite;
        var pagina = hayMas ? filas.subList(0, limite) : filas;
        var items = completar(dsl, pagina, Rastro.lectura(motivo), ip, ctx);
        return new Pagina(items, hayMas ? Optional.of(pagina.get(limite - 1).numero()) : Optional.empty());
    }

    List<AsientoConLineas> completar(
            DSLContext dsl, List<AsientoDelLibro> asientos, Rastro motivo, String ip, ContextoSesion ctx) {
        var movimientos = asientos.stream()
                .flatMap(a -> Stream.concat(
                        Stream.of(a.origenId()),
                        a.operacion().flatMap(AsientoDelLibro.Operacion::transaccionId).stream()))
                .distinct()
                .toList();
        rastro.dejar(dsl, movimientos, motivo, asientos.size(), ip, ctx);
        var lineas =
                libro.lineasDe(dsl, asientos.stream().map(AsientoDelLibro::id).toList());
        return asientos.stream()
                .map(a -> new AsientoConLineas(a, List.copyOf(lineas.getOrDefault(a.id(), List.of()))))
                .toList();
    }

    public record Consulta(
            Optional<String> origenTipo,
            Optional<UUID> origenId,
            Optional<LocalDate> desde,
            Optional<LocalDate> hasta,
            Optional<String> cuentaCodigo,
            Optional<String> moneda,
            Optional<Situacion> situacion,
            Optional<String> tipoDeMovimiento,
            Optional<Long> antesDeNumero) {

        static Consulta delPeriodo(PeriodoDeControl p, Optional<Long> antesDeNumero) {
            return new Consulta(
                    Optional.empty(),
                    Optional.empty(),
                    Optional.of(p.desde()),
                    Optional.of(p.hasta()),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    antesDeNumero);
        }

        /** Los dias del filtro son dias de Bolivia: el «hoy» del operador no es el de UTC. */
        Filtro filtro(boolean soloLosQueNoCuadran) {
            if (desde.isPresent() && hasta.isPresent() && hasta.get().isBefore(desde.get())) {
                throw new ErrorDeNegocio(CodigoError.de(24, 8), "El rango de fechas esta al reves.");
            }
            return new Filtro(
                    origenTipo,
                    origenId,
                    desde.map(d -> d.atStartOfDay(PeriodoDeControl.BOLIVIA).toOffsetDateTime()),
                    hasta.map(d ->
                            d.plusDays(1).atStartOfDay(PeriodoDeControl.BOLIVIA).toOffsetDateTime()),
                    cuentaCodigo,
                    moneda,
                    situacion,
                    tipoDeMovimiento,
                    soloLosQueNoCuadran,
                    antesDeNumero);
        }
    }

    public record Pagina(List<AsientoConLineas> items, Optional<Long> proximoAntesDeNumero) {}

    /** Los totales se suman de las lineas: el asiento no guarda un total que pueda contradecirlas. */
    public record AsientoConLineas(AsientoDelLibro asiento, List<Linea> lineas) {

        public List<Total> totales() {
            return AsientoDelLibro.totales(lineas);
        }

        public boolean cuadra() {
            return AsientoDelLibro.cuadra(lineas);
        }
    }

    /** AP-CU24-09 · 404. */
    public static class AsientoNoEncontrado extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public AsientoNoEncontrado(UUID asientoId) {
            super(CodigoError.de(24, 9), "Ese asiento no existe.");
        }
    }
}
