package bo.aportaya.nucleofinanciero.infraestructura;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Los retiros del socio no se encienden en produccion sin el dictamen L-11.
 *
 * <p>D4 y ADR-065 §2: el retiro del saldo del socio (CU-149) queda encendido solo en TEST hasta que exista el
 * dictamen L-11. Una variable de entorno mal puesta en el despliegue bastaba para encenderlo en produccion (hallazgo
 * H3 de R0 #620: el compose de Coolify traia {@code SOCIOS_RETIROS_HABILITADOS:-true}). Con el perfil
 * {@code production} y la bandera encendida, el proceso NO ARRANCA mientras nadie declare
 * {@code SOCIOS_RETIROS_DICTAMEN_L11=true}. Mismo patron que {@link GuardiaDeCuentasLogicas}.
 */
@Component
@Profile("production")
@ConditionalOnProperty(name = "aportaya.socios.retiros.habilitados", havingValue = "true")
class GuardiaDeRetirosDeSocio {

    GuardiaDeRetirosDeSocio(@Value("${aportaya.socios.retiros.dictamen-l11:false}") boolean dictamenL11) {
        if (!dictamenL11) {
            throw new IllegalStateException(
                    "Los retiros del socio estan encendidos en produccion sin el dictamen L-11 "
                            + "(SOCIOS_RETIROS_DICTAMEN_L11). Hasta que exista, solo TEST los enciende: apagá "
                            + "SOCIOS_RETIROS_HABILITADOS o declará el dictamen.");
        }
    }
}
