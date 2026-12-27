package bo.aportaya.publicidad.web;

import bo.aportaya.publicidad.aplicacion.CU114CorregirFactura;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** El controlador de publicidad es uno: toda prueba que lo levanta necesita tambien el doble de la correccion. */
abstract class DoblesDeCorreccionDeFactura {

    @MockitoBean
    CU114CorregirFactura correccionDeFactura;
}
