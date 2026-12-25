package bo.aportaya.kyc.infraestructura.clientes;

import bo.aportaya.kyc.dominio.puertos.VerificadorDeIdentidad;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * H3.S5.M1 · el adaptador por omision mientras no haya proveedor contratado: todo expediente es {@code DUDOSO} y va a la
 * bandeja de revision humana, que es el comportamiento anterior a la automatizacion. No inventa aprobaciones.
 */
@Component
@ConditionalOnProperty(name = "aportaya.kyc.verificador.proveedor", havingValue = "ninguno", matchIfMissing = true)
public class VerificadorNoContratado implements VerificadorDeIdentidad {

    @Override
    public Veredicto verificar(SolicitudDeVerificacion solicitud) {
        return Veredicto.dudoso("SIN_PROVEEDOR");
    }
}
