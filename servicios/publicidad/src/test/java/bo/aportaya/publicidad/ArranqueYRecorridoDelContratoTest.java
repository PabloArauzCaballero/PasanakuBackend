package bo.aportaya.publicidad;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de publicidad con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@TestPropertySource(
        properties = {
            "PUBLICIDAD_SERVICIO_CLAVE=",
            "ARCHIVOS_CLAVE=prueba",
            "PUBLICIDAD_ENTREGA_PEPPER=",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "publicidad";
    }
}
