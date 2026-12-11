package bo.aportaya.entregas.infraestructura;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * D35 · en produccion el desembolso automatico NO arranca sin proveedor real, y el real no existe hasta firmar el
 * contrato con la entidad financiera que administra el fideicomiso (Ley 393, arts. 371 y 373). Pedir la entrega
 * automatica o el ACH simulado en produccion es un error de despliegue: el simulado contestaria
 * «acreditado» sobre dinero que nadie movio (regla 91.3.1). Mismo patron que {@link GuardiaDeVerificacionDePrueba}.
 */
@Component
@Profile("production")
@ConditionalOnExpression("'${aportaya.entrega-automatica.habilitada:false}' == 'true'"
        + " or '${aportaya.proveedor-desembolso.ach-simulado.habilitado:false}' == 'true'")
class GuardiaDelDesembolsoSimulado {

    GuardiaDelDesembolsoSimulado() {
        throw new IllegalStateException(
                "El desembolso automatico o el proveedor simulado estan encendidos en produccion: no existe un proveedor"
                        + " de desembolso real todavia (D35, D30). Apagalos o contrata el ACH de la entidad del fideicomiso.");
    }
}
