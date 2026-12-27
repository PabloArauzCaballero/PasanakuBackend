package bo.aportaya.publicidad.socios.dominio;

import java.util.Optional;
import java.util.UUID;

/**
 * Puerto hacia {@code cumplimiento.cribarContraparte} (CU-143 paso 5). La razon social y el NIT viajan en el cuerpo y no
 * se persisten alla; la clave de idempotencia es la del pedido (la repetida devuelve el mismo cribado). Vacio = no
 * respondio (falla cerrado: 503 AP-CU143-08 y nada cambia).
 *
 * <p>Con {@code representante} se coteja tambien a esa persona: cumplimiento guarda su id, que tiene que ser el de una
 * cuenta, y exige su nombre (AP-CU143-12; E7, C3). Un beneficiario final no tiene cuenta: va en su propio campo, con su
 * nombre y su documento tal como se declaro, y sin representante. El pacto es
 * {@code contratos/pactos/publicidad-cumplimiento-cribar-contraparte.json}.
 */
public interface CribadoDeCumplimiento {

    /** O {@code representante} (se coteja al negocio y a esa persona) o {@code beneficiario} (solo a esa persona). */
    record Pedido(
            UUID socioId, String razonSocial, String nit, Representante representante, Beneficiario beneficiario) {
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

    record Beneficiario(String nombre, String documento) {
        @Override
        public String toString() {
            return "Beneficiario[REDACTADO]";
        }
    }

    /** {@code listasSimuladas}: se cotejo contra registros inventados (TEST); no vale como control real. */
    record Cribado(UUID cribadoId, String resultado, boolean listasSimuladas) {}

    Optional<Cribado> cribar(Pedido pedido, String claveDeIdempotencia);
}
