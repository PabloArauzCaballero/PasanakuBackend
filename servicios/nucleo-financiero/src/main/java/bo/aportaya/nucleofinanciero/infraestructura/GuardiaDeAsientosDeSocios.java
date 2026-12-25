package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.web.Interruptores;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Un entorno que asienta no puede dejar afuera a los negocios: con {@code CONSUMO_DE_SOCIOS_HABILITADO} apagado, la compra en la
 * tienda y el retiro del negocio mueven la plata y el mayor no se entera. En vez de avisar, el servicio no arranca.
 *
 * <p>El valor se lee igual que el consumidor ({@link Interruptores}): con {@code on} o {@code 1} Spring no lo crea.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
class GuardiaDeAsientosDeSocios {

    GuardiaDeAsientosDeSocios(@Value("${aportaya.contabilidad.consumo-de-socios.habilitado:false}") String socios) {
        if (!Interruptores.encendido(socios)) {
            throw new IllegalStateException(
                    "El consumo de asientos esta encendido y el de socios apagado: las compras y los retiros de negocios "
                            + "quedarian sin asiento. Pone CONSUMO_DE_SOCIOS_HABILITADO en true, escrito asi.");
        }
    }
}
