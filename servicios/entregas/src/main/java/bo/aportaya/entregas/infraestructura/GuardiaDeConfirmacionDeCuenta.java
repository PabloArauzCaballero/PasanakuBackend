package bo.aportaya.entregas.infraestructura;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Fuera de un perfil de prueba, la confirmacion no se apaga: el proceso no arranca (regla 90.3.4). */
@Component
@Profile("!local & !test")
class GuardiaDeConfirmacionDeCuenta {

    GuardiaDeConfirmacionDeCuenta(@Value("${aportaya.cuentas.exigir-segundo-factor:true}") boolean exigir) {
        if (!exigir) {
            throw new IllegalStateException("CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR solo se apaga en un perfil de prueba:"
                    + " el segundo factor es obligatorio.");
        }
    }
}
