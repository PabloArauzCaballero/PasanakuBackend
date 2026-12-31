package bo.aportaya.conversaciones.web;

import bo.aportaya.plataforma.pruebas.web.MatrizDeEnviosFallidos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;

/** La matriz es la comun; aca se levanta el controlador de este servicio. */
@PruebaWeb(EnviosFallidosController.class)
class EnviosFallidosControllerWebTest extends MatrizDeEnviosFallidos {

    EnviosFallidosControllerWebTest() {
        super("conversaciones");
    }
}
