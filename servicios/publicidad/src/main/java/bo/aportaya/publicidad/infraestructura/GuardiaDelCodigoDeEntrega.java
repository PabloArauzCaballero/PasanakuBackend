package bo.aportaya.publicidad.infraestructura;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * CU-167 · en produccion publicidad NO arranca sin el secreto de los codigos de entrega (regla 90.3.4): se venderia, y
 * ninguna compra se podria entregar ni cobrar. Fuera de produccion arranca y las entregas responden 503 AP-CU167-05.
 */
@Component
@Profile("production")
class GuardiaDelCodigoDeEntrega {

    GuardiaDelCodigoDeEntrega(@Value("${aportaya.publicidad.entrega.pepper}") String pepper) {
        if (pepper.isBlank()) {
            throw new IllegalStateException(
                    "Falta PUBLICIDAD_ENTREGA_PEPPER: sin ese secreto ninguna compra de la tienda se puede entregar.");
        }
    }
}
