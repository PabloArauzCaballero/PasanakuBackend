package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.AsientoConLineas;
import bo.aportaya.nucleofinanciero.dominio.CsvDeReportes;
import bo.aportaya.nucleofinanciero.dominio.PeriodoDeControl;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Rastro;
import bo.aportaya.nucleofinanciero.infraestructura.ReportesDelLibroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-193 · el mayor de una cuenta y las sumas y saldos de un periodo, en CSV. El diario es la exportacion del libro. Los dias
 * son de Bolivia y queda quien lo saco, en la misma transaccion.
 */
@Service
public class CU193ReportesDelLibro {

    private final Datos datos;
    private final ReportesDelLibroRepositorio reportes;
    private final LibroDeAsientosRepositorio libro;
    private final ConsultarLibroDeAsientos consulta;
    private final RastroDelLibro rastro;
    private final int tope;

    public CU193ReportesDelLibro(
            Datos datos,
            ReportesDelLibroRepositorio reportes,
            LibroDeAsientosRepositorio libro,
            ConsultarLibroDeAsientos consulta,
            RastroDelLibro rastro,
            @Value("${aportaya.contabilidad.exportacion.maximo-de-asientos}") int tope) {
        this.datos = datos;
        this.reportes = reportes;
        this.libro = libro;
        this.consulta = consulta;
        this.rastro = rastro;
        this.tope = tope;
    }

    @Transactional
    public Archivo sumasYSaldos(LocalDate desde, LocalDate hasta, String ip, ContextoSesion ctx) {
        var dias = dias(desde, hasta);
        return datos.conContexto(ctx, dsl -> {
            var sumas = reportes.sumas(dsl, dias.desde(), dias.antesDe());
            rastro.dejar(dsl, List.of(), new Rastro("Sumas y saldos: exportacion (CU-193)", true), 0, ip, ctx);
            return archivo(CsvDeReportes.sumasYSaldos(desde, hasta, sumas));
        });
    }

    @Transactional
    public Archivo mayor(String cuentaCodigo, LocalDate desde, LocalDate hasta, String ip, ContextoSesion ctx) {
        var dias = dias(desde, hasta);
        var filtro = new ConsultarLibroDeAsientos.Consulta(
                        Optional.empty(),
                        Optional.empty(),
                        Optional.of(desde),
                        Optional.of(hasta),
                        Optional.of(cuentaCodigo),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty())
                .filtro(false);
        return datos.conContexto(ctx, dsl -> {
            var cuenta = reportes.cuenta(dsl, cuentaCodigo)
                    .orElseThrow(() ->
                            new ErrorDeNegocio(CodigoError.de(193, 2), "No hay una cuenta con ese codigo en el plan."));
            var asientos = libro.asientos(dsl, filtro, tope + 1);
            if (asientos.size() > tope) {
                throw new ErrorDeNegocio(
                        CodigoError.de(193, 1),
                        "La cuenta tiene mas de " + tope + " asientos en esas fechas. Acorta el periodo.",
                        Map.of("tope", tope));
            }
            // Mismo rastro que el libro: una fila por persona alcanzada.
            var completos = consulta.completar(
                    dsl, asientos, new Rastro("Mayor de una cuenta: exportacion (CU-193)", true), ip, ctx);
            var inicial = reportes.saldoAl(dsl, cuenta, dias.desde());
            var lineas =
                    completos.stream().collect(Collectors.toMap(c -> c.asiento().id(), AsientoConLineas::lineas));
            return archivo(CsvDeReportes.mayor(cuenta, desde, hasta, inicial, asientos.reversed(), lineas));
        });
    }

    private record Dias(OffsetDateTime desde, OffsetDateTime antesDe) {}

    private static Dias dias(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde)) {
            throw new ErrorDeNegocio(CodigoError.de(24, 8), "El rango de fechas esta al reves.");
        }
        return new Dias(
                desde.atStartOfDay(PeriodoDeControl.BOLIVIA).toOffsetDateTime(),
                hasta.plusDays(1).atStartOfDay(PeriodoDeControl.BOLIVIA).toOffsetDateTime());
    }

    private static Archivo archivo(byte[] contenido) {
        try {
            return new Archivo(
                    contenido,
                    HexFormat.of()
                            .formatHex(MessageDigest.getInstance("SHA-256").digest(contenido)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }

    public record Archivo(byte[] contenido, String hash) {}
}
