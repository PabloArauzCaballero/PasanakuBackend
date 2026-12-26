package bo.aportaya.garantia;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de garantia con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@TestPropertySource(
        properties = {
            "GARANTIA_SERVICIO_CLAVE=",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "garantia";
    }
}
