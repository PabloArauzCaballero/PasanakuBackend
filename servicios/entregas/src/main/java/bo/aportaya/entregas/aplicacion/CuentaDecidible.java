package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.CuentaPorDecidir;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio.Decision;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-18 · si ESTE operador puede decidir la cuenta. La misma regla al mirarla y al decidirla: lo que se muestra por decidir no lo
 * rechaza despues la decision.
 */
final class CuentaDecidible {

    private CuentaDecidible() {}

    /**
     * La decision RECHAZADA que se revisa; vacio si nadie la decidio todavia. Una EN_REVISION sin decision detras (la rechazo el
     * verificador de prueba, o es anterior a guardar la decision) se decide como la primera vez.
     */
    static Optional<Decision> exigir(
            VerificacionDeCuentaRepositorio verificaciones, DSLContext dsl, CuentaPorDecidir cuenta, UUID operador) {
        if (cuenta.titularId().equals(operador)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 10), "No decidis sobre tu propia cuenta: la decide otro operador.");
        }
        boolean enRevision = CU18VerificarPorOperador.EN_REVISION.equals(cuenta.estado());
        if (!enRevision && !"PENDIENTE".equals(cuenta.estado())) {
            throw new CU18VerificarPorOperador.YaDecidida(cuenta.id(), cuenta.estado());
        }
        var revisada = enRevision ? verificaciones.rechazoVigente(dsl, cuenta.id()) : Optional.<Decision>empty();
        if (revisada.isPresent()) {
            if (revisada.get().verificadaPor().equals(operador)) {
                throw new CU18VerificarPorOperador.MismoOperadorQueRechazo();
            }
        } else if (verificaciones.deLaCuenta(dsl, cuenta.id()).isPresent()) {
            throw new CU18VerificarPorOperador.YaDecidida(cuenta.id(), cuenta.estado());
        }
        return revisada;
    }
}
