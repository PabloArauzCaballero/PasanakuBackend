package bo.aportaya.erp;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de erp con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@TestPropertySource(
        properties = {
            "ERP_SERVICIO_CLAVE=",
            "ARCHIVOS_URL=http://localhost:1",
            "ARCHIVOS_USUARIO=prueba",
            "ARCHIVOS_CLAVE=prueba",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "erp";
    }
}
