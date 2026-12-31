package bo.aportaya.entregas.infraestructura;

import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/** Pedir el banco simulado sin su proveedor no tumba el servicio: queda dicho en el registro. */
@Component
@ConditionalOnExpression("'${aportaya.proveedor-desembolso.ach-simulado.habilitado:false}' == 'true'"
        + " and '${aportaya.proveedor-desembolso.habilitado:false}' != 'true'")
class AvisoDeBancoSimuladoSinProveedor {

    AvisoDeBancoSimuladoSinProveedor() {
        LoggerFactory.getLogger(AvisoDeBancoSimuladoSinProveedor.class)
                .warn(
                        "ENTREGAS_ACH_SIMULADO_HABILITADO=true con ENTREGAS_PROVEEDOR_DESEMBOLSO_HABILITADO=false: el banco"
                                + " simulado queda APAGADO");
    }
}
