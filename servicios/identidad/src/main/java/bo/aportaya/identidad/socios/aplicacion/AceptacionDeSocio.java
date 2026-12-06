package bo.aportaya.identidad.socios.aplicacion;

import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.identidad.socios.infraestructura.BitacoraDeSocio;
import bo.aportaya.identidad.socios.infraestructura.TokensDeInvitacionDeSocio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * MKT Ola 2 (CU-145): la parte de socio de la aceptacion de una invitacion. {@code InvitacionesDeCuenta} la usa para
 * leer el token de socio cuando la lectura del operador no lo encuentra y para dejar el rastro de la aceptacion en
 * {@code comun.bitacora_evento}: el socio no es personal interno, asi que no entra en la bitacora ni en los eventos
 * del personal (R0 #639 H5).
 */
@Component
public class AceptacionDeSocio {

    private final TokensDeInvitacionDeSocio tokens;
    private final BitacoraDeSocio bitacora;

    public AceptacionDeSocio(TokensDeInvitacionDeSocio tokens, BitacoraDeSocio bitacora) {
        this.tokens = tokens;
        this.bitacora = bitacora;
    }

    public Optional<TokensDeCuentaRepositorio.Vigente> vigente(
            DSLContext dsl, String token, OffsetDateTime ahora, boolean paraActualizar) {
        return tokens.vigente(dsl, token, ahora, paraActualizar);
    }

    /** Si el token consumido era de socio, deja su rastro y devuelve {@code true}; si no, no toca nada. */
    public boolean registrarSiEsDeSocio(
            DSLContext dsl,
            TokensDeCuentaRepositorio.Vigente vigente,
            int sesionesCerradas,
            InvitacionesDeCuenta.Origen origen,
            OffsetDateTime ahora) {
        if (!tokens.esDeSocio(dsl, vigente.tokenId())) {
            return false;
        }
        UUID correlacion = UUID.fromString(origen.traza().id());
        bitacora.invitacionAceptada(
                dsl, vigente.usuarioId(), sesionesCerradas, origen.ip(), origen.agente(), correlacion, ahora);
        return true;
    }
}
