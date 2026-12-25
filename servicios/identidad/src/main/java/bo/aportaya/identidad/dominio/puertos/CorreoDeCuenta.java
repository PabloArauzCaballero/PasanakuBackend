package bo.aportaya.identidad.dominio.puertos;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import java.time.Duration;

/**
 * Canal que entrega al correo institucional del operador el enlace de un solo uso (P-1, P-4).
 *
 * <p>El enlace lleva el token en el fragmento ({@code #token=...}): el navegador no lo manda al
 * servidor y no queda en los registros de acceso (regla 90.2.2). Las implementaciones no lo
 * escriben en ningun log.
 */
public interface CorreoDeCuenta {

    void enviarInvitacion(String destino, String enlace, AlcanceDeCuenta alcance, Duration vigencia);

    /**
     * MKT Ola 2 (CU-145, R0-H4 de #639): la invitacion de un usuario de SOCIO, con texto propio del portal de socios.
     * El socio es externo: su correo no habla del backoffice interno (no le ensena a confiar en «invitaciones al
     * backoffice»). Un canal que no la implementa falla en lugar de mandar el correo del personal interno.
     */
    default void enviarInvitacionDeSocio(String destino, String enlace, Duration vigencia) {
        throw new UnsupportedOperationException("Este canal no manda invitaciones de socio");
    }

    /** E7 (CU-145): avisa que lo sumaron a un negocio a quien ya tiene acceso. No lleva credencial: solo el portal. */
    default void enviarAvisoDeSocio(String destino, String urlDelPortal) {
        throw new UnsupportedOperationException("Este canal no manda avisos de socio");
    }
}
