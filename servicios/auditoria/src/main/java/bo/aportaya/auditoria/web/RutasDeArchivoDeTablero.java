package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.DescargarTablero;
import bo.aportaya.auditoria.aplicacion.EscribirArchivo;
import bo.aportaya.auditoria.dominio.AreasVisibles;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

/** CU-98 · quien ve que en el tablero, y su descarga en CSV o PDF. Traduce y delega. */
abstract class RutasDeArchivoDeTablero extends RutasDeMetas {

    private ObjectProvider<DescargarTablero> descarga;
    private SesionDeLaPeticion quienDescarga;
    private Set<String> venTodo = Set.of();
    private Set<String> venElLibro = Set.of();

    @Autowired
    void conDescarga(
            ObjectProvider<DescargarTablero> descarga,
            SesionDeLaPeticion quienDescarga,
            @Value("${aportaya.indicadores.cargos-que-ven-todo}") Set<String> todo,
            @Value("${aportaya.indicadores.cargos-que-ven-el-libro}") Set<String> libro) {
        this.descarga = descarga;
        this.quienDescarga = quienDescarga;
        this.venTodo = Set.copyOf(todo);
        this.venElLibro = Set.copyOf(libro);
    }

    /** El permiso dejo pasar; QUE areas ve lo decide el servidor, no la pestaña del backoffice. */
    protected final Set<String> areasDe(String cargo) {
        return AreasVisibles.para(cargo, quienDescarga.permisos(), venTodo);
    }

    /** ADR-098: quienes ya ven cada movimiento en el libro. */
    protected final Publico publicoDe(String cargo) {
        return AreasVisibles.tieneCargo(cargo, quienDescarga.permisos(), venElLibro) ? Publico.LIBRO : Publico.AREAS;
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({
        "TABLERO_FINANCIERO_VER",
        "TABLERO_CONTABILIDAD_VER",
        "TABLERO_RIESGOS_VER",
        "TABLERO_CUMPLIMIENTO_VER",
        "TABLERO_OPERACIONES_VER",
        "TABLERO_SOPORTE_VER",
        "TABLERO_MARKETING_VER",
        "TABLERO_COMERCIAL_VER",
        "TABLERO_SISTEMAS_VER"
    })
    public ResponseEntity<Resource> descargarTableroEnArchivo(String periodo, String formato) {
        MapeoDeTablero.exigirPeriodo(periodo);
        Traza.marcarCasoDeUso("CU-98", "archivo " + periodo);
        var contexto = quienDescarga.actual();
        var pedido = EscribirArchivo.Formato.valueOf(formato);
        byte[] archivo = descarga.getObject()
                .ejecutar(periodo, pedido, contexto, areasDe(contexto.rol()), publicoDe(contexto.rol()));
        return RespuestaDeArchivo.de(archivo, pedido, "tablero-" + periodo);
    }
}
