package bo.aportaya.entregas;

import bo.aportaya.plataforma.pruebas.web.ControladorDobladoDeIdempotencia;
import bo.aportaya.plataforma.pruebas.web.PruebaDeIdempotenciaPersistida;
import org.springframework.context.annotation.Import;

/**
 * F1.L5.M09 · todas las mutaciones de entregas con `Idempotency-Key` persistida (ver la clase base).
 * Las propiedades son las que pide el arranque de este servicio (como en {@code ArranqueTest}).
 */
@Import(ControladorDobladoDeIdempotencia.ConfiguracionDelDoble.class)
@org.springframework.test.context.TestPropertySource(
        properties = {
            "ENTREGAS_STEP_UP_EXIGIDO_DESDE=2026-12-15T00:00:00Z",
            "ENTREGAS_LLAVE_CIFRADO_CUENTAS=llave-de-cifrado-de-prueba"
        })
class IdempotenciaPersistidaTest extends PruebaDeIdempotenciaPersistida {

    @Override
    protected String esquema() {
        return "entregas";
    }
}
