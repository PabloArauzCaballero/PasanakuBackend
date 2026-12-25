package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.AsientoConLineas;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.Consulta;
import bo.aportaya.nucleofinanciero.dominio.CsvDelLibro;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Rastro;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-193 · sacar del sistema lo filtrado del libro. El archivo no se guarda en ningun lado ni tiene enlace: se entrega en la
 * misma respuesta. Queda quien lo saco y de quien era la plata, en la misma transaccion.
 */
@Service
public class CU193ExportarElLibro {

    /** Mas que esto no es una consulta. No se recorta: un archivo incompleto que parece completo es peor que ninguno. */
    static final int TOPE = 5000;

    private final Datos datos;
    private final LibroDeAsientosRepositorio libro;
    private final ConsultarLibroDeAsientos consulta;

    public CU193ExportarElLibro(Datos datos, LibroDeAsientosRepositorio libro, ConsultarLibroDeAsientos consulta) {
        this.datos = datos;
        this.libro = libro;
        this.consulta = consulta;
    }

    @Transactional
    public Archivo exportar(Consulta q, String ip, ContextoSesion ctx) {
        var filtro = q.filtro(false);
        return datos.conContexto(ctx, dsl -> {
            var asientos = libro.asientos(dsl, filtro, TOPE + 1);
            if (asientos.size() > TOPE) {
                throw new ErrorDeNegocio(
                        CodigoError.de(193, 1),
                        "El filtro trae mas de " + TOPE + " asientos. Acota las fechas o la cuenta y volve a exportar.",
                        Map.of("tope", TOPE));
            }
            var completos = consulta.completar(
                    dsl, asientos, new Rastro("Libro de asientos: exportacion (CU-193)", true), ip, ctx);
            var numeros = libro.numerosDe(
                    dsl,
                    asientos.stream()
                            .flatMap(a -> Stream.concat(a.reversaDe().stream(), a.reversadoPor().stream()))
                            .toList());
            byte[] contenido = CsvDelLibro.escribir(
                    asientos,
                    completos.stream().collect(Collectors.toMap(c -> c.asiento().id(), AsientoConLineas::lineas)),
                    numeros);
            return new Archivo(contenido, sha256(contenido), asientos.size());
        });
    }

    private static String sha256(byte[] contenido) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }

    public record Archivo(byte[] contenido, String hash, int asientos) {}
}
