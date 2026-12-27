package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.infraestructura.AperturaRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.EnlaceRepositorio;
import bo.aportaya.publicidad.enlaces.infraestructura.PaginaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;

/** CU-187 · Aperturas por dia de un enlace o de una pagina. Cada dia del rango, tambien los de cero. */
@Service
public class ConsultarAperturas {

    private static final int POR_OMISION = 30;
    private static final int DIAS_DE_UN_ANIO = 366;

    private final TransaccionDeSocios transaccion;
    private final AperturaRepositorio aperturas;
    private final EnlaceRepositorio enlaces;
    private final PaginaRepositorio paginas;
    private final Reloj reloj;

    public ConsultarAperturas(
            TransaccionDeSocios transaccion,
            AperturaRepositorio aperturas,
            EnlaceRepositorio enlaces,
            PaginaRepositorio paginas,
            Reloj reloj) {
        this.transaccion = transaccion;
        this.aperturas = aperturas;
        this.enlaces = enlaces;
        this.paginas = paginas;
        this.reloj = reloj;
    }

    public Rango deEnlace(UUID id, LocalDate desde, LocalDate hasta, ContextoSesion ctx) {
        return leer(Apertura.ENLACE, id, desde, hasta, ctx);
    }

    public Rango dePagina(UUID id, LocalDate desde, LocalDate hasta, ContextoSesion ctx) {
        return leer(Apertura.PAGINA, id, desde, hasta, ctx);
    }

    private Rango leer(String tipo, UUID id, LocalDate desde, LocalDate hasta, ContextoSesion ctx) {
        LocalDate fin = hasta == null ? LocalDate.ofInstant(reloj.ahora(), ContadorDeAperturas.BOLIVIA) : hasta;
        LocalDate inicio = desde == null ? fin.minusDays(POR_OMISION - 1L) : desde;
        if (inicio.isAfter(fin) || ChronoUnit.DAYS.between(inicio, fin) >= DIAS_DE_UN_ANIO) {
            throw new ErrorDeNegocio(CodigoError.de(187, 1), "Elegí un rango de hasta un año, en orden.");
        }
        var filas = transaccion.en(ctx, dsl -> {
            if (Apertura.ENLACE.equals(tipo)) {
                enlaces.uno(dsl, id).orElseThrow(EnlaceNoEncontrado::new);
            } else {
                paginas.una(dsl, id).orElseThrow(PaginaNoEncontrada::new);
            }
            return aperturas.entre(dsl, tipo, id, inicio, fin);
        });
        var dias = new ArrayList<Dia>();
        for (LocalDate dia = inicio; !dia.isAfter(fin); dia = dia.plusDays(1)) {
            dias.add(dia(dia, filas));
        }
        return new Rango(inicio, fin, List.copyOf(dias));
    }

    private static Dia dia(LocalDate dia, List<AperturaRepositorio.Fila> filas) {
        var delDia = filas.stream().filter(f -> f.dia().equals(dia)).toList();
        return new Dia(
                dia,
                suma(delDia, f -> !f.robot() && Apertura.VISTA.equals(f.tipo())),
                suma(delDia, f -> !f.robot() && Apertura.CLIC.equals(f.tipo())),
                suma(delDia, f -> !f.robot() && Apertura.ESCANEO.equals(f.tipo())),
                suma(delDia, AperturaRepositorio.Fila::robot));
    }

    private static long suma(List<AperturaRepositorio.Fila> filas, Predicate<AperturaRepositorio.Fila> cuales) {
        return filas.stream()
                .filter(cuales)
                .mapToLong(AperturaRepositorio.Fila::total)
                .sum();
    }

    public record Rango(LocalDate desde, LocalDate hasta, List<Dia> dias) {}

    /** Las tres primeras sin robots; los robots van aparte. */
    public record Dia(LocalDate dia, long vistas, long clics, long escaneos, long robots) {}
}
