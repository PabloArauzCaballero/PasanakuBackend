package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Si un destino pidio no recibir mas.
 *
 * <p>La pregunta CU-69 de {@code grupos} antes de invitar a alguien: **a quien se dio
 * de baja no se le escribe, aunque quien invita no lo sepa**. La lista de supresion es
 * de este servicio y nadie mas la puede leer (invariante 11).
 *
 * <p>Cuentan las bajas de todos los canales, tambien los apagados: quien pregunta puede traer un telefono, y las bajas de un
 * telefono quedan con SMS o WHATSAPP. Quien pidio no recibir por uno, pidio no recibir.
 *
 * <p>Una baja de {@code TODAS} vale para cualquier categoria, igual que al despachar ({@link DespachoDeAviso}): es la que
 * deja quien contesta «BAJA» (CU-82).
 */
@Service
public class ConsultarSupresion {

    private final Datos datos;
    private final SupresionRepositorio supresiones;

    public ConsultarSupresion(Datos datos, SupresionRepositorio supresiones) {
        this.datos = datos;
        this.supresiones = supresiones;
    }

    @Transactional(readOnly = true)
    public boolean estaSuprimido(String identificador, String categoria, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> supresiones.estaSuprimidoEnAlguno(dsl, identificador, categoria));
    }
}
