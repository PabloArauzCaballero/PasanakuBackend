package bo.aportaya.kyc.dominio.puertos;

import java.util.UUID;

/**
 * H4.S3.M4 (AMB-F5, opcion a) · si una verificacion de correo ya se confirmo y es de ESE correo.
 *
 * <p>El borrador del alta se guarda sin sesion: el control compensatorio era leer {@code identidad.token_verificacion}
 * en la misma base. Esa tabla es de identidad, asi que ahora se le pregunta a identidad. Que el token no exista, que no
 * este confirmado o que sea de otro correo es el mismo {@code AP-CU01-09} de siempre; que identidad no responda es
 * {@code AP-CU01-13}. En ningun caso se guarda nada.
 */
public interface CorreoConfirmado {

    /** Vuelve si la verificacion esta confirmada para ese correo; si no, lanza {@code ErrorDeNegocio}. */
    void comprobar(UUID verificacionId, String correo);
}
