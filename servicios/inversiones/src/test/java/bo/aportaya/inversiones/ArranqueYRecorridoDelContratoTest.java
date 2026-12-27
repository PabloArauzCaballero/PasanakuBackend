package bo.aportaya.inversiones;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;

/** Todas las operaciones de inversiones con entradas invalidas (ver la clase base). */
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "inversiones";
    }
}
