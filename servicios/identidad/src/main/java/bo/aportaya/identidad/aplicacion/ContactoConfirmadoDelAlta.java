package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.EntradaRegistro;
import bo.aportaya.identidad.dominio.CanalDeVerificacion;
import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.identidad.infraestructura.VerificacionCelularRepositorio;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** El contacto que la persona confirmo antes del alta: su correo o su celular (CU-01). */
@Component
public class ContactoConfirmadoDelAlta {

    private final VerificacionCorreoRepositorio correos;
    private final VerificacionCelularRepositorio celulares;
    private final CodigoPorWhatsApp pasarela;

    @Autowired
    public ContactoConfirmadoDelAlta(
            VerificacionCorreoRepositorio correos,
            VerificacionCelularRepositorio celulares,
            CodigoPorWhatsApp pasarela) {
        this.correos = correos;
        this.celulares = celulares;
        this.pasarela = pasarela;
    }

    /** Sin celular: para armar el alta a mano en las pruebas del correo. */
    public ContactoConfirmadoDelAlta(VerificacionCorreoRepositorio correos) {
        this(correos, null, null);
    }

    /**
     * Antes de mirar ninguna cuenta. Por WhatsApp no viaja correo: uno sin confirmar puede ser de otra persona, y con el
     * se retomaria su cuenta incompleta o se le ocuparia la direccion.
     */
    void validar(EntradaRegistro entrada) {
        if (entrada.canalVerificacion() != CanalDeVerificacion.WHATSAPP) {
            return;
        }
        if (pasarela == null || !pasarela.habilitado()) {
            throw SolicitarVerificacionCelular.noDisponible();
        }
        if (entrada.correo() != null || entrada.verificacionTelefonoId() == null) {
            throw new ErrorDeNegocio(CodigoError.de(1, 28), "Confirma tu celular antes de crear la cuenta.");
        }
    }

    /** En la transaccion del alta; {@code usuario} nulo en el senuelo: mismas comprobaciones, sin vincular. */
    void exigir(DSLContext dsl, EntradaRegistro entrada, UUID usuario, OffsetDateTime ahora) {
        if (entrada.canalVerificacion() == CanalDeVerificacion.CORREO) {
            if (entrada.verificacionCorreoId() == null) {
                throw new ErrorDeNegocio(CodigoError.de(1, 11), "Confirma tu correo antes de crear la cuenta.");
            }
            correos.vincularAlAlta(dsl, entrada.verificacionCorreoId(), entrada.correo(), usuario, ahora);
        } else if (entrada.canalVerificacion() == CanalDeVerificacion.WHATSAPP) {
            celulares.vincularAlAlta(dsl, entrada.verificacionTelefonoId(), entrada.telefonoE164(), usuario, ahora);
        }
    }
}
