package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Si un telefono ya tiene cuenta.
 *
 * <p>La pregunta {@code grupos} antes de invitar: invitar a quien ya es participante es
 * ruido, y para saberlo hay que poder ir del telefono al usuario.
 *
 * <p>Devuelve el identificador y nada mas. Sin permiso, una ruta que contesta si un
 * telefono tiene cuenta es una forma de enumerar clientes.
 */
@Service
public class BuscarPorTelefono {

    private final Datos datos;
    private final UsuarioRepositorio usuarios;

    public BuscarPorTelefono(Datos datos, UsuarioRepositorio usuarios) {
        this.datos = datos;
        this.usuarios = usuarios;
    }

    /** D9 (H7.S5.M2 fila 2): si la busqueda encuentra a una persona deja rastro sobre ella, misma transaccion. */
    @Transactional
    public Optional<UUID> ejecutar(String telefonoE164, ContextoSesion ctx, String ipOrigen) {
        // El organizador tiene permiso para esta consulta, pero la fila de la
        // persona invitada no es suya. La API expone solo el UUID, nunca la fila.
        ContextoSesion interno =
                ContextoSesion.deSistema(ctx.usuarioId(), new Traza(ctx.traza().id()));
        return datos.conContexto(interno, dsl -> {
            Optional<UUID> encontrado = usuarios.porTelefono(dsl, telefonoE164);
            encontrado.ifPresent(persona -> RastroDeLectura.registrar(
                    dsl,
                    ctx.usuarioId(),
                    persona,
                    "TELEFONO",
                    "CU-69: busqueda de una persona por telefono (GRUPO_ADMINISTRAR)",
                    ipOrigen,
                    java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC)));
            return encontrado;
        });
    }
}
