package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.plataforma.documentos.CsvDeDocumento;
import bo.aportaya.plataforma.documentos.DemasiadosDocumentosALaVez;
import bo.aportaya.plataforma.documentos.Documento;
import bo.aportaya.plataforma.documentos.DocumentoDemasiadoLargo;
import bo.aportaya.plataforma.documentos.EscritorDeDocumento;
import bo.aportaya.plataforma.documentos.GeneracionDemasiadoLenta;
import bo.aportaya.plataforma.documentos.PdfDeDocumento;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** El formato de un archivo descargable y sus dos fallas previsibles: no entra en un PDF, o hay otro generandose. */
@Component
public class EscribirArchivo {

    private static final int REINTENTAR_EN_SEGUNDOS = 10;

    private final int maximoDePaginas;

    public EscribirArchivo(@Value("${auditoria.archivos.maximo-de-paginas}") int maximoDePaginas) {
        this.maximoDePaginas = maximoDePaginas;
    }

    public byte[] en(
            Formato formato,
            Documento documento,
            List<List<String>> filas,
            UUID solicitante,
            CodigoError noEntra,
            CodigoError ocupado) {
        EscritorDeDocumento escritor = formato == Formato.PDF
                ? PdfDeDocumento.para(solicitante, maximoDePaginas)
                : CsvDeDocumento.paraPersonas();
        var salida = new ByteArrayOutputStream();
        try {
            escritor.escribir(documento, fila -> filas.forEach(fila), salida);
        } catch (DocumentoDemasiadoLargo | GeneracionDemasiadoLenta largo) {
            throw new ErrorDeNegocio(noEntra, "No entra en un PDF: bajalo en planilla (CSV).");
        } catch (DemasiadosDocumentosALaVez hayOtro) {
            throw new ServicioNoDisponible(
                    ocupado,
                    "Ya estamos preparando otro archivo. Proba de nuevo en unos segundos.",
                    REINTENTAR_EN_SEGUNDOS);
        }
        return salida.toByteArray();
    }

    public enum Formato {
        CSV("text/csv;charset=UTF-8"),
        PDF("application/pdf");

        private final String tipo;

        Formato(String tipo) {
            this.tipo = tipo;
        }

        public String tipo() {
            return tipo;
        }

        public String extension() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
