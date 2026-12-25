package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Linea;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Filtro;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-24 · el libro de asientos para Contabilidad y Auditoria. El permiso lo exige la pagina; aca se arma la pagina y se deja
 * el rastro de la lectura (regla 90.2.7) en la misma transaccion: si el rastro no se puede escribir, no se muestra nada.
 */
@Service
public class ConsultarLibroDeAsientos {

    /** Los dias del filtro son dias de Bolivia: el «hoy» del operador no es el de UTC. */
    private static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");

    private final Datos datos;
    private final LibroDeAsientosRepositorio libro;
    private final Reloj reloj;

    public ConsultarLibroDeAsientos(Datos datos, LibroDeAsientosRepositorio libro, Reloj reloj) {
        this.datos = datos;
        this.libro = libro;
        this.reloj = reloj;
    }

    @Transactional
    public Pagina listar(Consulta q, int limite, String ip, ContextoSesion ctx) {
        if (q.desde().isPresent()
                && q.hasta().isPresent()
                && q.hasta().get().isBefore(q.desde().get())) {
            throw new ErrorDeNegocio(CodigoError.de(24, 8), "El rango de fechas esta al reves.");
        }
        var filtro = new Filtro(
                q.origenTipo(),
                q.origenId(),
                q.desde().map(d -> d.atStartOfDay(BOLIVIA).toOffsetDateTime()),
                q.hasta().map(d -> d.plusDays(1).atStartOfDay(BOLIVIA).toOffsetDateTime()),
                q.cuentaCodigo(),
                q.antesDeNumero());
        return datos.conContexto(ctx, dsl -> {
            // Uno de mas para saber si hay otra pagina sin contar toda la tabla.
            var filas = libro.asientos(dsl, filtro, limite + 1);
            boolean hayMas = filas.size() > limite;
            var pagina = hayMas ? filas.subList(0, limite) : filas;
            var items = completar(dsl, pagina, "Libro de asientos: listado (CU-24)", ip, ctx);
            return new Pagina(items, hayMas ? Optional.of(pagina.get(limite - 1).numero()) : Optional.empty());
        });
    }

    @Transactional
    public AsientoConLineas ver(UUID asientoId, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var asiento = libro.asiento(dsl, asientoId).orElseThrow(() -> new AsientoNoEncontrado(asientoId));
            return completar(dsl, List.of(asiento), "Libro de asientos: asiento " + asientoId + " (CU-24)", ip, ctx)
                    .get(0);
        });
    }

    private List<AsientoConLineas> completar(
            DSLContext dsl, List<AsientoDelLibro> asientos, String motivo, String ip, ContextoSesion ctx) {
        var personas = libro.personasDe(
                dsl, asientos.stream().map(AsientoDelLibro::origenId).toList());
        // Una consulta que no toca la plata de nadie tambien deja rastro: de quien pregunto.
        libro.registrarLectura(
                dsl,
                ctx.usuarioId(),
                personas.isEmpty() ? List.of(ctx.usuarioId()) : personas,
                motivo,
                asientos.size(),
                ip,
                reloj.ahora().atOffset(ZoneOffset.UTC));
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
            Optional<Long> antesDeNumero) {}

    public record Pagina(List<AsientoConLineas> items, Optional<Long> proximoAntesDeNumero) {}

    /** Los totales se suman de las lineas: el asiento no guarda un total que pueda contradecirlas. */
    public record AsientoConLineas(AsientoDelLibro asiento, List<Linea> lineas) {

        public BigDecimal totalDebe() {
            return lineas.stream().map(Linea::debe).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal totalHaber() {
            return lineas.stream().map(Linea::haber).reduce(BigDecimal.ZERO, BigDecimal::add);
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
