package bo.aportaya.notificaciones;

import bo.aportaya.plataforma.pruebas.web.ControladorDobladoDeIdempotencia;
import bo.aportaya.plataforma.pruebas.web.PruebaDeIdempotenciaPersistida;
import org.springframework.context.annotation.Import;

/**
 * F1.L5.M09 · todas las mutaciones de notificaciones con `Idempotency-Key` persistida (ver la clase base).
 * Las propiedades son las que pide el arranque de este servicio (como en {@code ArranqueTest}).
 */
@Import(ControladorDobladoDeIdempotencia.ConfiguracionDelDoble.class)
@org.springframework.test.context.TestPropertySource(
        properties = {"WEBHOOK_SECRETO=secreto-de-prueba-solo-para-pruebas"})
class IdempotenciaPersistidaTest extends PruebaDeIdempotenciaPersistida {

    @Override
    protected String esquema() {
        return "notificaciones";
    }
}
