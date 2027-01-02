package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Volver a identificarse con la clave, con la sesion abierta. Mismo tope y misma espera creciente que el cambio de clave.
 * Devuelve si coincidio en vez de lanzar: el fallo tiene que quedar escrito.
 */
@Service
public class ReidentificacionPorClave {

    private final Datos datos;
    private final AccesoRepositorio accesos;
    private final UsuarioRepositorio usuarios;
    private final HasheadorDeCredencial hasheador;
    private final FrenoDelCambioDeClave freno;
    private final Reloj reloj;

    public ReidentificacionPorClave(
            Datos datos,
            AccesoRepositorio accesos,
            UsuarioRepositorio usuarios,
            HasheadorDeCredencial hasheador,
            FrenoDelCambioDeClave freno,
            Reloj reloj) {
        this.datos = datos;
        this.accesos = accesos;
        this.usuarios = usuarios;
        this.hasheador = hasheador;
        this.freno = freno;
        this.reloj = reloj;
    }

    @ConTurno
    @Transactional
    public boolean coincide(char[] clave, ContextoSesion ctx, InvitacionesDeCuenta.Origen origen) {
        return datos.conContexto(ctx, dsl -> {
            accesos.serializarPorUsuario(dsl, ctx.usuarioId());
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            freno.exigirSinEspera(dsl, ctx.usuarioId(), ahora);
            boolean coincide = usuarios.hashDeCredencial(dsl, ctx.usuarioId())
                    .filter(hash -> hasheador.coincide(clave, hash))
                    .isPresent();
            if (!coincide) {
                freno.anotarFallo(dsl, ctx, origen, ahora);
            }
            return coincide;
        });
    }
}
