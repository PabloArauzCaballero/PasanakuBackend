package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.FiltroDeUsuariosInternos;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoResumen;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F1.L6.M09 (SEG-003): la exportacion del personal interno la arma el servicio dueno del dato, con permiso propio
 * ({@code USUARIOS_INTERNOS_EXPORTAR}) y rastro de lectura por persona exportada, en la misma transaccion: si el
 * rastro no se puede escribir, no sale ningun archivo. No lleva correo ni telefono (respuesta minima).
 */
@Service
public class ExportarUsuariosInternos {

    /** Tope de filas de un archivo; no es una cifra regulatoria. Mas alla se acota con los filtros. */
    static final int FILAS_MAXIMAS_DEL_ARCHIVO = 5000;

    private static final int POR_PAGINA = 100;
    private static final String JUSTIFICACION = "CU-08: exportacion de usuarios internos (USUARIOS_INTERNOS_EXPORTAR)";

    private final Datos datos;
    private final UsuariosInternosRepositorio repositorio;
    private final Reloj reloj;

    public ExportarUsuariosInternos(Datos datos, UsuariosInternosRepositorio repositorio, Reloj reloj) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    @Transactional
    public String exportar(String estado, String rol, String busqueda, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            List<UsuarioInternoResumen> filas = new ArrayList<>();
            OffsetDateTime antesDe = null;
            UUID antesDeId = null;
            while (filas.size() < FILAS_MAXIMAS_DEL_ARCHIVO) {
                var pagina = repositorio.listar(
                        dsl,
                        new FiltroDeUsuariosInternos(estado, rol, busqueda, POR_PAGINA, antesDe, antesDeId),
                        ahora);
                filas.addAll(pagina);
                if (pagina.size() < POR_PAGINA) {
                    break;
                }
                var ultima = pagina.get(pagina.size() - 1);
                antesDe = ultima.getCreadoEn();
                antesDeId = ultima.getId();
            }
            filas.stream()
                    .map(UsuarioInternoResumen::getUsuarioId)
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl, ctx.usuarioId(), persona, "FICHA_PARTICIPANTE", JUSTIFICACION, ipOrigen, ahora));
            return aCsv(filas);
        });
    }

    public static String aCsv(List<UsuarioInternoResumen> filas) {
        StringBuilder csv = new StringBuilder("codigoPublico,nombres,apellidos,departamento,cargo,estado,roles\n");
        for (UsuarioInternoResumen f : filas) {
            csv.append(celda(f.getCodigoPublico()))
                    .append(',')
                    .append(celda(f.getNombres()))
                    .append(',')
                    .append(celda(f.getApellidos()))
                    .append(',')
                    .append(celda(f.getDepartamento()))
                    .append(',')
                    .append(celda(f.getCargo()))
                    .append(',')
                    .append(celda(f.getEstado()))
                    .append(',')
                    .append(celda(f.getRoles() == null ? "" : String.join(" ", f.getRoles())))
                    .append('\n');
        }
        return csv.toString();
    }

    /** Una celda CSV; si empieza con un caracter de formula se neutraliza (inyeccion de formulas en planillas). */
    public static String celda(String valor) {
        String v = valor == null ? "" : valor;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
