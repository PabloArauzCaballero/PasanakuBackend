package bo.aportaya.entregas;

import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Arma {@link CU28AnularOrden} para las pruebas, con la transaccion real de {@link BaseDeEntregas} y un proveedor de
 * pagos DOBLE declarado (regla 65): el contrato de cancelacion del proveedor no existe todavia (P-14).
 */
final class FabricaDeAnulacion {

    /** Para los casos que NO deben preguntarle al proveedor (la orden no llego a el): si se lo llama, la prueba falla. */
    static final CancelacionDeDesembolso PROVEEDOR_QUE_NO_SE_LLAMA = (orden, proveedor, clave) -> {
        throw new AssertionError("no se le pregunta al proveedor por una orden que no llego a el");
    };

    private FabricaDeAnulacion() {}

    static CU28AnularOrden con(Datos datos, ExigenciaDeStepUp stepUp, CancelacionDeDesembolso proveedor) {
        return new CU28AnularOrden(
                datos,
                new DesembolsoRepositorio(),
                new RetencionDeOrdenRepositorio(),
                new EntregaRepositorio(),
                stepUp,
                proveedor,
                BaseDeEntregas.transaccion,
                Reloj.delSistema(),
                Duration.ofHours(24));
    }

    /**
     * El proveedor en los tres niveles del contrato: CONFIRMA (con referencia), no se sabe (DESCONOCIDA o se cae con una
     * excepcion, como un timeout) y RECHAZA. Guarda cada pedido para comprobar la clave de idempotencia.
     */
    static final class ProveedorDoble implements CancelacionDeDesembolso {

        final List<String> claves = new ArrayList<>();
        private Respuesta siguiente = Respuesta.desconocida();
        private boolean caido;

        ProveedorDoble confirma(String referencia) {
            siguiente = new Respuesta(Resultado.CONFIRMADA, referencia);
            caido = false;
            return this;
        }

        ProveedorDoble noSabe() {
            siguiente = Respuesta.desconocida();
            caido = false;
            return this;
        }

        ProveedorDoble rechaza() {
            siguiente = new Respuesta(Resultado.RECHAZADA, null);
            caido = false;
            return this;
        }

        ProveedorDoble seCae() {
            caido = true;
            return this;
        }

        @Override
        public Respuesta cancelar(UUID ordenId, UUID proveedorId, String claveIdempotencia) {
            claves.add(claveIdempotencia);
            if (caido) {
                throw new IllegalStateException("timeout del proveedor (doble)");
            }
            return siguiente;
        }
    }
}
