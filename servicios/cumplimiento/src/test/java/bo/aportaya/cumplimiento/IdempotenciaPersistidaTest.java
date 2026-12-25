package bo.aportaya.cumplimiento;

import bo.aportaya.plataforma.pruebas.web.ControladorDobladoDeIdempotencia;
import bo.aportaya.plataforma.pruebas.web.PruebaDeIdempotenciaPersistida;
import org.springframework.context.annotation.Import;

/**
 * E7 · todas las mutaciones de cumplimiento con `Idempotency-Key` persistida (ver la clase base).
 * Las propiedades son las que pide el arranque de este servicio (como en {@code ArranqueTest}).
 */
@Import(ControladorDobladoDeIdempotencia.ConfiguracionDelDoble.class)
@org.springframework.test.context.TestPropertySource(
        properties = {"CUMPLIMIENTO_SERVICIO_TELEFONO=", "CUMPLIMIENTO_SERVICIO_CLAVE="})
class IdempotenciaPersistidaTest extends PruebaDeIdempotenciaPersistida {

    @Override
    protected String esquema() {
        return "cumplimiento";
    }
}
