package bo.aportaya.nucleofinanciero;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** Todas las operaciones de nucleo-financiero con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
@ActiveProfiles("test")
@TestPropertySource(
        properties = {
            "CUENTA_PUENTE_CUSTODIA=00000000-0000-0000-0000-0000000000c0",
            "SALDO_MAXIMO_BILLETERA_BOB=1000000.00",
            "SALDO_MAXIMO_BILLETERA_USD=150000.00",
            "QR_INTERNO_CLAVE=clave-de-prueba-de-los-qr-internos-0001",
        })
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "nucleo-financiero";
    }
}
