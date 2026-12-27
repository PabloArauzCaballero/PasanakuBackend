package bo.aportaya.kyc;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de kyc con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@TestPropertySource(
        properties = {
            "ARCHIVOS_URL=http://archivos-de-prueba:9000",
            "ARCHIVOS_USUARIO=prueba",
            "ARCHIVOS_CLAVE=prueba",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "kyc";
    }
}
