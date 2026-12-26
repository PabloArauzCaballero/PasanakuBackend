package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * {@code consultarVinculoConElNegocio}: si alguien es parte del negocio o dejo de serlo hace menos de esos meses (condicion
 * 188). Un negocio que no existe es 404, y lo que no se pueda averiguar tiene que fallar: con un «no» se podria firmar un retiro.
 */
@Component
public class VinculosConElNegocio {

    private final TransaccionDeSocios tx;
    private final UsuariosDelSocioRepositorio usuarios;
    private final Reloj reloj;

    public VinculosConElNegocio(TransaccionDeSocios tx, UsuariosDelSocioRepositorio usuarios, Reloj reloj) {
        this.tx = tx;
        this.usuarios = usuarios;
        this.reloj = reloj;
    }

    public boolean vinculado(UUID socioId, UUID usuarioId, int meses, ContextoSesion ctx) {
        var desde = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC).minusMonths(meses);
        return tx.comoSistema(ctx, dsl -> {
            usuarios.estadoDelSocio(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            return usuarios.vinculadoDesde(dsl, socioId, usuarioId, desde);
        });
    }
}
