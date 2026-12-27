package bo.aportaya.erp;

import bo.aportaya.plataforma.pruebas.web.ControladorDobladoDeIdempotencia;
import bo.aportaya.plataforma.pruebas.web.PruebaDeIdempotenciaPersistida;
import org.springframework.context.annotation.Import;

/**
 * F1.L5.M09 · todas las mutaciones de erp con `Idempotency-Key` persistida (ver la clase base).
 * Las propiedades son las que pide el arranque de este servicio (como en {@code ArranqueTest}).
 */
@Import(ControladorDobladoDeIdempotencia.ConfiguracionDelDoble.class)
@org.springframework.test.context.TestPropertySource(
        properties = {
            "ERP_SERVICIO_CLAVE=",
            "ARCHIVOS_URL=http://localhost:1",
            "ARCHIVOS_USUARIO=prueba",
            "ARCHIVOS_CLAVE=prueba-sin-almacen"
        })
class IdempotenciaPersistidaTest extends PruebaDeIdempotenciaPersistida {

    @Override
    protected String esquema() {
        return "erp";
    }
}
