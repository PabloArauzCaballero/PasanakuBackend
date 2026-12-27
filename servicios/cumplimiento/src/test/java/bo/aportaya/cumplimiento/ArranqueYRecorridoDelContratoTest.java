package bo.aportaya.cumplimiento;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de cumplimiento con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@TestPropertySource(
        properties = {
            "CUMPLIMIENTO_SERVICIO_CLAVE=",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "cumplimiento";
    }
}
