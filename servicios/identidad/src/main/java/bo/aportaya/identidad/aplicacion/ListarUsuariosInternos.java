package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.FiltroDeUsuariosInternos;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoResumen;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Listado paginado de personal interno (GU-17): como mucho {@code limite} filas, cursor {@code (antesDe, antesDeId)}.
 *
 * <p>Un cursor a medias se rechaza en vez de ignorarse: ignorarlo devolveria la primera pagina y el cliente la
 * tomaria por la siguiente, repitiendo filas sin saberlo.
 */
@Service
public class ListarUsuariosInternos {

    /** AP-CU08-12 (09 a 11 son de los accesos de CU-08): el cursor llego con una sola de sus dos mitades. */
    static final CodigoError FILTRO_DE_LISTADO_INVALIDO = CodigoError.de(8, 12);

    private final Datos datos;
    private final UsuariosInternosRepositorio repositorio;
    private final Reloj reloj;

    public ListarUsuariosInternos(Datos datos, UsuariosInternosRepositorio repositorio, Reloj reloj) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    /** D9 (H7.S5.M2 fila 10): una fila de rastro por persona listada, misma transaccion; sin origen no se lee. */
    @Transactional
    public List<UsuarioInternoResumen> listar(
            String estado,
            String rol,
            String busqueda,
            Integer limite,
            OffsetDateTime antesDe,
            UUID antesDeId,
            ContextoSesion ctx,
            String ipOrigen) {
        if ((antesDe == null) != (antesDeId == null)) {
            throw new ErrorDeNegocio(
                    FILTRO_DE_LISTADO_INVALIDO,
                    "El cursor del listado va con antesDe y antesDeId juntos, o sin ninguno.");
        }
        FiltroDeUsuariosInternos filtro = new FiltroDeUsuariosInternos(
                estado,
                rol,
                busqueda,
                limite == null ? FiltroDeUsuariosInternos.FILAS_POR_PAGINA : limite,
                antesDe,
                antesDeId);
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            List<UsuarioInternoResumen> filas = repositorio.listar(dsl, filtro, ahora);
            filas.stream()
                    .map(UsuarioInternoResumen::getUsuarioId)
                    .distinct()
                    .forEach(persona -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            persona,
                            "FICHA_PARTICIPANTE",
                            "CU-08: listado de usuarios internos (USUARIOS_INTERNOS_LEER)",
                            ipOrigen,
                            ahora));
            return filas;
        });
    }
}
