package bo.aportaya.conversaciones;

import bo.aportaya.plataforma.pruebas.web.PruebaDelRecorridoDelContrato;

/** Todas las operaciones de conversaciones con entradas invalidas (ver la clase base). Las propiedades son las que pide su arranque. */
class ArranqueYRecorridoDelContratoTest extends PruebaDelRecorridoDelContrato {

    @Override
    protected String servicio() {
        return "conversaciones";
    }
}
