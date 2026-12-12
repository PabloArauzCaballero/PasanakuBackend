package bo.aportaya.nucleofinanciero.infraestructura;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Un mapeo de cuentas logicas SINTETICO no entra a produccion.
 *
 * <p>El mapeo de {@code FONDO_DE_GARANTIA}, {@code POZO_GRUPO} y {@code DESEMBOLSO_CONFIRMADO} al plan MINIMO real (2.1.03,
 * 2.1.02 y 1.1.01; H4.S1.M1 retiro el arbol 9 sintetico) es un SUPUESTO que contabilidad todavia no confirmo: sirve para
 * ejercitar el consumo de asientos, no para asentar dinero real. Con el perfil {@code production} y el consumo
 * encendido, el proceso NO ARRANCA hasta que contabilidad entregue el mapeo definitivo (ambiguedad A5) y alguien
 * declare {@code CUENTAS_LOGICAS_APTO_PRODUCCION=true}. Es la contracara de {@code apto_produccion=false} de las
 * semillas: la marca no vale si nada la mira al arrancar.
 */
@Component
@Profile("production")
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
class GuardiaDeCuentasLogicas {

    GuardiaDeCuentasLogicas(
            @Value("${aportaya.contabilidad.cuentas-logicas.apto-produccion:false}") boolean aptoProduccion) {
        if (!aptoProduccion) {
            throw new IllegalStateException(
                    "El consumo de asientos esta encendido en produccion con un mapeo de cuentas "
                            + "logicas que no esta declarado apto para produccion (CUENTAS_LOGICAS_APTO_PRODUCCION). "
                            + "El mapeo no esta confirmado por contabilidad: apagá CONSUMO_DE_ASIENTOS_HABILITADO o cargá el mapeo "
                            + "definitivo de contabilidad.");
        }
    }
}
