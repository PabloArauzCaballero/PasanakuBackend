package bo.aportaya.entregas.infraestructura;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * La validacion SIMULADA de cuentas de cobro no entra a produccion (CORR-A H2, mismo patron que
 * {@code GuardiaDeRecargaDePrueba} de nucleo-financiero).
 *
 * <p>{@link VerificadorDeCuentaLocal} solo existe con los perfiles {@code local} y {@code test}: en produccion la ruta
 * de prueba ya responde 404. Esta guardia dice, ademas, que pedir {@code aportaya.cuentas.verificacion.modo=prueba} en
 * produccion es un error de despliegue: dejaria cuentas VERIFICADAS sin que nadie haya mirado la titularidad, y una
 * cuenta verificada es adonde se manda la plata del grupo (regla 91.3.3).
 */
@Component
@Profile("production")
@ConditionalOnProperty(name = "aportaya.cuentas.verificacion.modo", havingValue = "prueba")
class GuardiaDeVerificacionDePrueba {

    GuardiaDeVerificacionDePrueba() {
        throw new IllegalStateException(
                "aportaya.cuentas.verificacion.modo=prueba en produccion: la validacion simulada verifica cuentas sin"
                        + " mirar la titularidad. Las cuentas las decide un operador (P-25).");
    }
}
