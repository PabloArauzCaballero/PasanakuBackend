package bo.aportaya.aportes;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de aportes con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@ActiveProfiles("test")
@TestPropertySource(
        properties = {
            "APORTES_WEBHOOK_SECRETO=secreto-webhook-solo-para-el-arranque-de-prueba",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "aportes";
    }
}
