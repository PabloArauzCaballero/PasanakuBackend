package bo.aportaya.kyc.dominio.puertos;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * H4.S3.M4 (AMB-F10) · los datos de contacto del titular de un expediente, que son de identidad.
 *
 * <p>Hasta el corte salian de un JOIN con {@code identidad.usuario}. Separados los servicios, kyc no lee la base de
 * otro (regla 98.1.1) y tampoco los copia en la suya: se los pide a identidad cuando los necesita, por lote, y no los
 * guarda. Un {@code usuarioId} que identidad no conoce simplemente no aparece en el mapa.
 *
 * <p>Si identidad no responde (caida, timeout, circuito abierto o sin credencial de servicio), la implementacion lanza
 * {@code ErrorDeNegocio} {@code AP-CU01-13}: el pedido falla con un error del contrato, nunca con un 500 ni con datos a
 * medias.
 */
public interface TitularesDeIdentidad {

    /** Los titulares de esos usuarios. Los que identidad no conoce no estan. */
    Map<UUID, Titular> de(Collection<UUID> usuarioIds);

    /**
     * Lo mismo, pero el rastro de la lectura queda a nombre de {@code tokenDelOperador} (el token de acceso de quien
     * origino la lectura fuera de kyc, AMB-F15) cuando viene; si es {@code null}, a nombre de la peticion en curso.
     */
    default Map<UUID, Titular> aNombreDe(Collection<UUID> usuarioIds, String tokenDelOperador) {
        return de(usuarioIds);
    }

    /** Lo minimo que muestra el portal de riesgo para localizar a la persona. */
    record Titular(
            UUID usuarioId,
            String nombres,
            String apellidos,
            String telefono,
            String correo,
            java.time.LocalDate fechaNacimiento,
            Integer edad) {

        /** Una identidad anterior a la fecha: sin ella, la ficha lo dice. */
        public Titular(UUID usuarioId, String nombres, String apellidos, String telefono, String correo) {
            this(usuarioId, nombres, apellidos, telefono, correo, null, null);
        }

        public String nombreCompleto() {
            return nombres + " " + apellidos;
        }
    }
}
