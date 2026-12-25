package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio;
import java.time.OffsetDateTime;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-09 §4b · cuantos pedidos sin sesion se aceptan por dia: por correo nuevo, por la cuenta que se pide, por aparato y por
 * direccion de red. Al llegar al tope la respuesta es la misma y no sale ningun correo.
 */
@Component
public class TopesDeRecuperacionAsistida {

    private final RecuperacionAsistidaRepositorio pedidos;
    private final int porCorreo;
    private final int porCuenta;
    private final int porAparato;
    private final int porOrigen;

    public TopesDeRecuperacionAsistida(
            RecuperacionAsistidaRepositorio pedidos,
            @Value("${aportaya.acceso.recuperacion.asistidas-por-correo-y-dia:3}") int porCorreo,
            @Value("${aportaya.acceso.recuperacion.asistidas-por-cuenta-y-dia:5}") int porCuenta,
            @Value("${aportaya.acceso.recuperacion.asistidas-por-aparato-y-dia:5}") int porAparato,
            @Value("${aportaya.acceso.recuperacion.asistidas-por-origen-y-dia:200}") int porOrigen) {
        this.pedidos = pedidos;
        this.porCorreo = porCorreo;
        this.porCuenta = porCuenta;
        this.porAparato = porAparato;
        this.porOrigen = porOrigen;
    }

    boolean superados(
            DSLContext dsl,
            String correoNuevo,
            String ip,
            String huellaIdentificador,
            String huellaAparato,
            OffsetDateTime ahora) {
        return pedidos.pedidosDelDiaA(dsl, correoNuevo, ahora) >= porCorreo
                || pedidos.pedidosDelDiaPor(dsl, huellaIdentificador, ahora) >= porCuenta
                || (huellaAparato != null && pedidos.pedidosDelDiaDelAparato(dsl, huellaAparato, ahora) >= porAparato)
                || pedidos.pedidosDelDiaDesde(dsl, ip, ahora) >= porOrigen;
    }
}
