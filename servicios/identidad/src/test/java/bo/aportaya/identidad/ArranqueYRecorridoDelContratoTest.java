package bo.aportaya.identidad;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de identidad con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@TestPropertySource(
        properties = {
            "aportaya.entorno.descartable=true",
            "INVITACIONES_CLAVE=invitaciones-sinteticas-de-prueba-0000000000",
            "MFA_LLAVES=1:llave-sintetica-de-prueba-de-32-caracteres-o-mas",
            "MFA_LLAVE_VIGENTE=1",
            "IDENTIDAD_STEP_UP_V1_HASTA=2026-12-15T00:00:00Z",
            "ARCHIVOS_URL=http://archivos-de-prueba:9000",
            "ARCHIVOS_USUARIO=prueba",
            "ARCHIVOS_CLAVE=prueba",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "identidad";
    }
}
