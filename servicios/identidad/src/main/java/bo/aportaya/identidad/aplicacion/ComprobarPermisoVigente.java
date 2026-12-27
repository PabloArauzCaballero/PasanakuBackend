package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PermisosEfectivos;
import bo.aportaya.identidad.dominio.PuedeAutenticarse;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Si una persona tiene HOY alguno de esos permisos o cargos, para quien le va a mandar algo que solo le corresponde
 * mientras lo tenga (CU-98, D4). Lo mismo que se calcula al emitir su token: lo revocado o vencido no cuenta, y una
 * cuenta que no puede entrar no tiene ninguno. Contesta si o no: no enumera lo que la persona tiene.
 */
@Service
public class ComprobarPermisoVigente {

    private final Datos datos;
    private final AccesosRepositorio accesos;
    private final UsuarioRepositorio usuarios;
    private final Reloj reloj;

    public ComprobarPermisoVigente(Datos datos, AccesosRepositorio accesos, UsuarioRepositorio usuarios, Reloj reloj) {
        this.datos = datos;
        this.accesos = accesos;
        this.usuarios = usuarios;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public boolean alguno(UUID usuarioId, Collection<String> pedidos, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        // El contexto es el del titular, como al emitir su token: bajo su politica de fila.
        var propio =
                ContextoSesion.de(usuarioId, "BACKOFFICE", new Traza(ctx.traza().toString()));
        return datos.conContexto(propio, dsl -> {
            if (!PuedeAutenticarse.segun(usuarios.estadoDe(dsl, usuarioId))) {
                return false;
            }
            Set<String> vigentes = new HashSet<>(PermisosEfectivos.de(accesos.asignacionesDe(dsl, usuarioId), ahora));
            vigentes.addAll(accesos.codigosDeRolesVigentes(dsl, usuarioId, ahora));
            return pedidos.stream().anyMatch(vigentes::contains);
        });
    }
}
