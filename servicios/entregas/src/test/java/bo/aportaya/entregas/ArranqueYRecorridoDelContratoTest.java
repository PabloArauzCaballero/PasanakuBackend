package bo.aportaya.entregas;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de entregas con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@TestPropertySource(
        properties = {
            "ENTREGAS_STEP_UP_EXIGIDO_DESDE=2026-12-15T00:00:00Z",
            "ENTREGAS_LLAVE_CIFRADO_CUENTAS=llave-de-cifrado-de-prueba",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "entregas";
    }
}
