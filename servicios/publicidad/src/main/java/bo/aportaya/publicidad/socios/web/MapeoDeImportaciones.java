package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Vista;
import bo.aportaya.publicidad.web.generado.modelo.ErrorDeCelda;
import bo.aportaya.publicidad.web.generado.modelo.FilaDeImportacion;
import bo.aportaya.publicidad.web.generado.modelo.FilaDeImportacionDatos;
import bo.aportaya.publicidad.web.generado.modelo.ImportacionDeCatalogo;

/**
 * CU-144 · de la vista del caso de uso al contrato {@code publicidad.yaml} 1.4.0. Los datos de la fila salen tal cual se
 * leyeron (el precio invalido tambien, para que la persona lo vea en su celda); la clave interna de la imagen en el
 * almacen nunca sale.
 */
public final class MapeoDeImportaciones {

    private MapeoDeImportaciones() {}

    public static ImportacionDeCatalogo importacion(Vista v) {
        var c = v.cabecera();
        var salida = new ImportacionDeCatalogo(
                        c.id(),
                        c.socioId(),
                        ImportacionDeCatalogo.FormatoEnum.fromValue(c.formato()),
                        ImportacionDeCatalogo.EstadoEnum.fromValue(c.estado()),
                        c.filasTotal(),
                        c.filasValidas(),
                        c.filasConError(),
                        v.filas().stream().map(MapeoDeImportaciones::fila).toList(),
                        c.creadaEn())
                .confirmadaEn(c.confirmadaEn());
        v.proximoCursor().ifPresent(salida::proximoCursor);
        return salida;
    }

    static FilaDeImportacion fila(Fila f) {
        var d = f.datos();
        var datos = new FilaDeImportacionDatos()
                .titulo(d.get("titulo"))
                .texto(d.get("texto"))
                .precio(d.get("precio"))
                .stock(d.get("stock"))
                .entregaEstimadaDias(d.get("entregaEstimadaDias"))
                .categoria(d.get("categoria"))
                .imagen(d.get("imagen"))
                .vigenteHasta(d.get("vigenteHasta"));
        return new FilaDeImportacion(
                        f.numero(),
                        FilaDeImportacion.EstadoEnum.fromValue(f.estado()),
                        datos,
                        f.errores().stream()
                                .map(e -> new ErrorDeCelda(
                                        ErrorDeCelda.ColumnaEnum.fromValue(e.columna()),
                                        ErrorDeCelda.CodigoEnum.fromValue(e.codigo()),
                                        e.mensaje()))
                                .toList())
                .publicacionId(f.publicacionId());
    }
}
