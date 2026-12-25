package bo.aportaya.nucleofinanciero.infraestructura;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Las simulaciones de dinero no entran a un ambiente real: pedirlas ahi es un error de despliegue y el proceso no
 * arranca, en vez de ignorarlo en silencio. Mismo criterio que {@link GuardiaDeRecargaDePrueba}, tambien en staging.
 */
@Component
@Profile(PerfilDePrueba.NO)
class GuardiaDeSimulaciones {

    GuardiaDeSimulaciones(
            @Value("${aportaya.retiro.desembolso.modo:proveedor}") String desembolso,
            @Value("${aportaya.qr.negocio-de-prueba.socio:}") String negocioDePrueba,
            @Value("${aportaya.transferencia.exigir-segundo-factor:true}") boolean confirmarTransferencias,
            @Value("${aportaya.compra.exigir-segundo-factor:true}") boolean confirmarCompras) {
        if ("prueba".equals(desembolso)) {
            throw new IllegalStateException("RETIRO_DESEMBOLSO_MODO=prueba fuera de un perfil de prueba: daria por"
                    + " pagado un retiro que nunca salio.");
        }
        if (!negocioDePrueba.isBlank()) {
            throw new IllegalStateException(
                    "QR_NEGOCIO_DE_PRUEBA_SOCIO fuera de un perfil de prueba: cualquiera podria cobrar como ese negocio.");
        }
        if (!confirmarTransferencias || !confirmarCompras) {
            throw new IllegalStateException("TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR y COMPRA_EXIGIR_SEGUNDO_FACTOR solo se"
                    + " apagan en un perfil de prueba: el segundo factor es obligatorio.");
        }
    }
}
