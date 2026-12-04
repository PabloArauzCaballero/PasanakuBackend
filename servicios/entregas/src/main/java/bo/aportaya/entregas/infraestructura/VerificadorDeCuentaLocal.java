package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.VerificadorDeCuentaDePrueba;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * El doble de {@code local}/{@code test} del verificador de titularidad (CORR-A H2). Mismo patron que
 * {@code RecargasProveedorLocal} de nucleo-financiero: {@code @Profile({"local","test"})} y una propiedad que lo pide
 * explicitamente ({@code aportaya.cuentas.verificacion.modo=prueba}). En {@code production} la guardia
 * {@link GuardiaDeVerificacionDePrueba} tumba el arranque si alguien pide este modo.
 *
 * <p>Tres niveles del contrato (regla 65): un numero cualquiera queda VERIFICADA; uno que termina en la terminacion
 * rechazada configurada queda RECHAZADA, para poder ver el camino del rechazo desde la app; y lo que no es una cuenta
 * PENDIENTE propia lo rechaza el caso de uso antes de llegar aca.
 */
@Component
@Profile({"local", "test"})
@ConditionalOnProperty(name = "aportaya.cuentas.verificacion.modo", havingValue = "prueba")
public class VerificadorDeCuentaLocal implements VerificadorDeCuentaDePrueba {

    private final String terminacionRechazada;

    public VerificadorDeCuentaLocal(
            @Value("${aportaya.cuentas.verificacion.terminacion-rechazada}") String terminacionRechazada) {
        if (terminacionRechazada == null || !terminacionRechazada.matches("\\d{4}")) {
            throw new IllegalStateException(
                    "aportaya.cuentas.verificacion.terminacion-rechazada tiene que ser de cuatro digitos");
        }
        this.terminacionRechazada = terminacionRechazada;
    }

    @Override
    public String decidir(String numeroEnmascarado) {
        return numeroEnmascarado != null && numeroEnmascarado.endsWith(terminacionRechazada)
                ? "RECHAZADA"
                : "VERIFICADA";
    }
}
