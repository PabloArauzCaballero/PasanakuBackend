package bo.aportaya.aportes.infraestructura;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Fuera de un perfil de prueba, la confirmacion no se apaga: el proceso no arranca (regla 90.3.4). */
@Component
@Profile("!local & !test")
class GuardiaDeConfirmacionDePago {

    GuardiaDeConfirmacionDePago(
            @Value("${aportaya.pago-con-saldo.exigir-segundo-factor:true}") boolean confirmarCuotas) {
        if (!confirmarCuotas) {
            throw new IllegalStateException("CUOTA_EXIGIR_SEGUNDO_FACTOR solo se apaga en un perfil de prueba: el"
                    + " segundo factor es obligatorio.");
        }
    }
}
