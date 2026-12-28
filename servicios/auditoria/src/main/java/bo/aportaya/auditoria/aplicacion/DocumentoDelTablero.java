package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas.MotivoOculto;
import bo.aportaya.plataforma.documentos.Documento;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * El tablero de CU-98 como documento. Recibe la salida YA filtrada y con lo oculto sin numero: aca no se decide que se
 * ve, solo se escribe, y por eso el archivo no puede mostrar mas que la pantalla.
 */
final class DocumentoDelTablero {

    private DocumentoDelTablero() {}

    static Documento de(CU98PublicarTablero.SalidaTablero tablero) {
        var datos = new ArrayList<Documento.Dato>();
        datos.add(new Documento.Dato("Período", tablero.periodo()));
        datos.add(new Documento.Dato(
                "Indicadores", String.valueOf(tablero.indicadores().size())));
        if (tablero.provisorio()) {
            datos.add(new Documento.Dato("Aviso", "Provisorio: hay cifras que todavía pueden cambiar"));
        }
        return new Documento(
                "Tablero de indicadores",
                datos,
                List.of(
                        new Documento.Columna("Indicador", Documento.Tipo.TEXTO, 4),
                        new Documento.Columna("Valor", Documento.Tipo.NUMERO),
                        new Documento.Columna("Unidad", Documento.Tipo.TEXTO, 2),
                        new Documento.Columna("Meta", Documento.Tipo.NUMERO),
                        new Documento.Columna("Variación", Documento.Tipo.NUMERO),
                        new Documento.Columna("Estado", Documento.Tipo.TEXTO, 4)),
                List.of());
    }

    static List<List<String>> filas(CU98PublicarTablero.SalidaTablero tablero) {
        var filas = new ArrayList<List<String>>();
        tablero.indicadores()
                .forEach(i -> filas.add(List.of(
                        i.nombre(),
                        numero(i.valor()),
                        i.unidad(),
                        numero(i.meta()),
                        numero(i.variacionPeriodoAnterior()),
                        i.oculto()
                                .map(DocumentoDelTablero::motivo)
                                .orElse(i.provisorio() ? "Provisorio" : "Publicado"))));
        tablero.sinValor().forEach(s -> filas.add(List.of(s.codigo(), "", "", "", "", "Sin valor: " + s.motivo())));
        return filas;
    }

    private static String numero(Optional<BigDecimal> valor) {
        return valor.map(BigDecimal::toPlainString).orElse("");
    }

    private static String motivo(MotivoOculto motivo) {
        return "Oculto: "
                + switch (motivo) {
                    case SOLO_LIBRO -> "lo ven solo Tesorería, Contabilidad y Auditoría";
                    case SOLO_POR_MES -> "se publica por mes, no por día";
                    case FALTAN_MESES -> "el año se muestra con sus doce meses publicados";
                    case POCAS_PERSONAS -> "hay muy pocas personas detrás de la cifra";
                    case SIN_MEDIR -> "no se sabe cuántas personas hay detrás de la cifra";
                    case UNA_PARTE_DOMINA -> "una sola parte concentra casi todo";
                    case TODAVIA_NO -> "se publica una semana después del cierre";
                    case FUERA_DE_PLAZO -> "no estaba listo cuando se publicó el mes";
                };
    }
}
