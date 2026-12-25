package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PuedeAutenticarse;
import bo.aportaya.identidad.infraestructura.PersonaQueRecuperaRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * La unica respuesta a «¿esta cuenta se recupera por autoservicio?» (CU-09 §4): una persona, nunca personal interno ni una
 * cuenta de servicio; en un estado que puede ingresar; y sin un freno que no sea el de los intentos. Se mira al pedir y
 * otra vez al confirmar: entre las dos la cuenta pudo cambiar.
 */
final class PersonaQueRecupera {

    private final UsuarioRepositorio usuarios;
    private final PersonaQueRecuperaRepositorio personas;

    PersonaQueRecupera(UsuarioRepositorio usuarios, PersonaQueRecuperaRepositorio personas) {
        this.usuarios = usuarios;
        this.personas = personas;
    }

    boolean puede(DSLContext dsl, UUID usuario, OffsetDateTime ahora) {
        Optional<String> estado = usuarios.estadoDe(dsl, usuario);
        return !usuarios.perfilDe(dsl, usuario).esOperador()
                && (PuedeAutenticarse.segun(estado) || PuedeAutenticarse.conAlcanceRestringido(estado, false))
                && !personas.esPersonalInternoODeServicio(dsl, usuario)
                && !personas.tieneOtroBloqueo(dsl, usuario, ahora);
    }
}
