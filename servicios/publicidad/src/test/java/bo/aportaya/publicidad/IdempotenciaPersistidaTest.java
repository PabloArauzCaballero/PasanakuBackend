package bo.aportaya.publicidad;

import bo.aportaya.plataforma.pruebas.web.ControladorDobladoDeIdempotencia;
import bo.aportaya.plataforma.pruebas.web.PruebaDeIdempotenciaPersistida;
import org.springframework.context.annotation.Import;

/**
 * F1.L5.M09 · todas las mutaciones de publicidad con `Idempotency-Key` persistida (ver la clase base).
 * Las propiedades son las que pide el arranque de este servicio (como en {@code ArranqueTest}).
 */
@Import(ControladorDobladoDeIdempotencia.ConfiguracionDelDoble.class)
@org.springframework.test.context.TestPropertySource(
        properties = {
            "PUBLICIDAD_SERVICIO_CLAVE=",
            "ARCHIVOS_CLAVE=prueba",
            "PUBLICIDAD_ENTREGA_PEPPER=",
            "SOCIOS_KYB_NIVEL_KYC_MINIMO=BASICO"
        })
class IdempotenciaPersistidaTest extends PruebaDeIdempotenciaPersistida {

    @Override
    protected String esquema() {
        return "publicidad";
    }
}
