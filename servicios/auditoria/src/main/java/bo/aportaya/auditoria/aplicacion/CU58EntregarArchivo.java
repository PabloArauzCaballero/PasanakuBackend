package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.HuellaDeResultado;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.infraestructura.ArchivoDeReporteRepositorio;
import bo.aportaya.auditoria.infraestructura.EjecutorDeConsulta;
import bo.aportaya.auditoria.infraestructura.ReporteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.documentos.Documento;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-58 · entregar el archivo de una exportacion.
 *
 * <p>No hay almacen de archivos de reportes, asi que el archivo se arma de nuevo con la consulta y los parametros
 * guardados, y solo sale si su huella es la de la ejecucion: se entrega lo que se pidio, o nada. Un reporte con datos
 * sensibles va cifrado por definicion y todavia no hay con que cifrarlo: no se entrega.
 *
 * <p>El de indicadores se recorta a lo que quien lo pide ve en el tablero (areas y publicacion).
 */
@Service
public class CU58EntregarArchivo {

    private static final String INDICADORES = "KPI_PLATAFORMA";
    private static final Pattern DECIMAL = Pattern.compile("-?\\d+(\\.\\d+)?");

    private final Datos datos;
    private final CU58DescargarExportacion descargas;
    private final ReporteRepositorio reportes;
    private final ArchivoDeReporteRepositorio archivos;
    private final EjecutorDeConsulta ejecutor;
    private final CU98PublicarTablero tablero;
    private final EscribirArchivo escribir;
    private final Reloj reloj;

    public CU58EntregarArchivo(
            Datos datos,
            CU58DescargarExportacion descargas,
            ReporteRepositorio reportes,
            ArchivoDeReporteRepositorio archivos,
            EjecutorDeConsulta ejecutor,
            CU98PublicarTablero tablero,
            EscribirArchivo escribir,
            Reloj reloj) {
        this.datos = datos;
        this.descargas = descargas;
        this.reportes = reportes;
        this.archivos = archivos;
        this.ejecutor = ejecutor;
        this.tablero = tablero;
        this.escribir = escribir;
        this.reloj = reloj;
    }

    @Transactional
    public Entrega ejecutar(UUID exportacionId, Quien quien) {
        var ctx = quien.contexto();
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var exportacion = descargas.autorizar(dsl, exportacionId, ctx, ahora);
            var origen = archivos.origen(dsl, exportacionId).orElseThrow();
            var definicion = reportes.definicion(dsl, origen.definicionId())
                    .filter(ReporteRepositorio.Definicion::activa)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(58, 1), "Ese reporte esta dado de baja."));
            // El permiso se vuelve a mirar: pudo quitarse despues de ejecutar.
            if (!quien.permisos().contains(definicion.permisoRequerido())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(58, 1),
                        "Necesitas el permiso " + definicion.permisoRequerido() + " para ese reporte.");
            }
            var formato = formatoDe(origen.formato());
            if (exportacion.estaCifrado()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(58, 8),
                        "El archivo de este reporte va cifrado y todavia no se entrega por aca.");
            }

            var filas = ejecutor.correr(dsl, definicion.consultaBase(), definicion.esperados(), origen.parametros())
                    .filas();
            if (!HuellaDeResultado.de(filas).equals(origen.huella())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(58, 9), "Los datos cambiaron desde que se ejecuto: volve a pedir el reporte.");
            }
            if (INDICADORES.equals(origen.tipo())) {
                filas = soloLoQueVe(filas, origen.parametros().get("periodo"), quien);
            }

            descargas.contar(dsl, exportacionId, ctx);
            byte[] archivo = escribir.en(
                    formato,
                    documento(origen, filas),
                    filas,
                    ctx.usuarioId(),
                    CodigoError.de(58, 8),
                    CodigoError.de(58, 10));
            return new Entrega(archivo, formato);
        });
    }

    private List<List<String>> soloLoQueVe(List<List<String>> filas, String periodo, Quien quien) {
        var salida = tablero.ejecutar(
                new CU98PublicarTablero.EntradaTablero(periodo, "GLOBAL", java.util.Optional.empty(), 1),
                quien.contexto(),
                quien.duenos(),
                quien.publico());
        Set<String> suyos = Stream.concat(
                        salida.indicadores().stream().map(CU98PublicarTablero.Indicador::codigo),
                        salida.sinValor().stream().map(CU98PublicarTablero.SinValor::codigo))
                .collect(Collectors.toSet());
        // La primera columna de la definicion es el codigo. Lo que la pantalla oculta sale sin numero.
        Set<String> ocultos = salida.indicadores().stream()
                .filter(i -> i.oculto().isPresent())
                .map(CU98PublicarTablero.Indicador::codigo)
                .collect(Collectors.toSet());
        return filas.stream()
                .filter(f -> suyos.contains(f.get(0)))
                .map(f -> ocultos.contains(f.get(0)) ? sinValor(f) : f)
                .toList();
    }

    /** codigo, nombre, valor, unidad, meta, motivo, calculado_en. */
    private static List<String> sinValor(List<String> fila) {
        return IntStream.range(0, fila.size())
                .mapToObj(i -> i == 2 ? "" : i == 5 && fila.get(i).isEmpty() ? "Oculto" : fila.get(i))
                .toList();
    }

    private static Documento documento(ArchivoDeReporteRepositorio.Origen origen, List<List<String>> filas) {
        var columnas = IntStream.range(0, origen.columnas().size())
                .mapToObj(i -> new Documento.Columna(origen.columnas().get(i), tipoDe(filas, i)))
                .toList();
        var datos = origen.parametros().entrySet().stream()
                .map(p -> new Documento.Dato(p.getKey(), p.getValue()))
                .toList();
        return new Documento(origen.nombre(), datos, columnas, List.of());
    }

    private static Documento.Tipo tipoDe(List<List<String>> filas, int columna) {
        var valores = filas.stream()
                .map(f -> f.get(columna))
                .filter(v -> !v.isEmpty())
                .toList();
        return !valores.isEmpty()
                        && valores.stream().allMatch(v -> DECIMAL.matcher(v).matches())
                ? Documento.Tipo.NUMERO
                : Documento.Tipo.TEXTO;
    }

    private static EscribirArchivo.Formato formatoDe(String formato) {
        return switch (formato) {
            case "CSV" -> EscribirArchivo.Formato.CSV;
            case "PDF" -> EscribirArchivo.Formato.PDF;
            default ->
                throw new ErrorDeNegocio(
                        CodigoError.de(58, 8), "Ese formato todavia no se entrega: pedilo en CSV o PDF.");
        };
    }

    public record Quien(ContextoSesion contexto, Set<String> permisos, Set<String> duenos, Publico publico) {}

    public record Entrega(byte[] archivo, EscribirArchivo.Formato formato) {}
}
