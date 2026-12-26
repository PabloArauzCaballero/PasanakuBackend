package bo.aportaya.transparencia;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de transparencia con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@TestPropertySource(
        properties = {
            "TRANSPARENCIA_SERVICIO_CLAVE=",
            "CERTIFICADOS_CLAVE_FIRMA=clave-de-prueba-no-es-un-secreto-real",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "transparencia";
    }
}
