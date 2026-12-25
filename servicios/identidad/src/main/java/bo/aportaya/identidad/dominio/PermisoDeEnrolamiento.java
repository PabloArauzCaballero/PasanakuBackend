package bo.aportaya.identidad.dominio;

import java.time.OffsetDateTime;

/**
 * CU-194 · El permiso corto y de un solo uso para enrolar el primer autenticador. No es un token de acceso: es opaco, no
 * lleva firma ni permisos, y solo lo reconocen las operaciones de {@code /cuenta/invitacion}.
 */
public record PermisoDeEnrolamiento(String token, OffsetDateTime venceEn) {
    @Override
    public String toString() {
        return "PermisoDeEnrolamiento[token=REDACTADO, venceEn=" + venceEn + "]";
    }
}
