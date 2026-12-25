package bo.aportaya.publicidad.socios.dominio;

import java.util.Optional;
import java.util.UUID;

/**
 * Puerto hacia {@code cumplimiento.cribarContraparte} (CU-143 paso 5). La razon social y el NIT viajan en el cuerpo y no
 * se persisten alla; la clave de idempotencia es la del pedido (la repetida devuelve el mismo cribado). Vacio = no
 * respondio (falla cerrado: 503 AP-CU143-08 y nada cambia).
 *
 * <p>Con {@code representante} se coteja tambien a esa persona: cumplimiento guarda su id, que tiene que ser el de una
 * cuenta real, y exige su nombre (AP-CU143-12; E7, C3). Un beneficiario final no tiene cuenta: va como la contraparte
 * misma, con SU nombre y SU documento, y sin representante (E7, C14).
 */
public interface CribadoDeCumplimiento {

    /** {@code documento}: el NIT del negocio o el documento del beneficiario; el contrato pide 5 a 15 digitos. */
    record Pedido(UUID socioId, String nombre, String documento, Representante representante) {
        @Override
        public String toString() {
            return "Pedido[" + socioId + "]";
        }
    }

    record Representante(UUID usuarioId, String nombre) {
        @Override
        public String toString() {
            return "Representante[" + usuarioId + "]";
        }
    }

    /** {@code listasSimuladas}: se cotejo contra registros inventados (TEST); no vale como control real. */
    record Cribado(UUID cribadoId, String resultado, boolean listasSimuladas) {}

    Optional<Cribado> cribar(Pedido pedido, String claveDeIdempotencia);
}
