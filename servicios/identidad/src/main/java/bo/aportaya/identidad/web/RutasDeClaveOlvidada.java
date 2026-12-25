package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU09ConfirmarClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CU09PedirClaveOlvidada;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.web.generado.CuentaApi;
import bo.aportaya.identidad.web.generado.modelo.EntradaConfirmacionDeClaveOlvidada;
import bo.aportaya.identidad.web.generado.modelo.EntradaPedidoDeClaveOlvidada;
import bo.aportaya.identidad.web.generado.modelo.SalidaConfirmacionDeClaveOlvidada;
import bo.aportaya.identidad.web.generado.modelo.SalidaPedidoDeClaveOlvidada;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.web.seguridad.Publico;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/**
 * {@code /cuenta/clave-olvidada*}: la persona que olvido su clave, sin sesion (CU-09 §4-§5). Traduce y delega. El rechazo se
 * convierte en 422 DESPUES del commit, para que el intento errado quede escrito. {@link CuentaController} la completa: todo
 * {@code /cuenta/*} es una sola interfaz generada.
 */
abstract class RutasDeClaveOlvidada implements CuentaApi {

    static final String MENSAJE =
            "Si ese dato tiene una cuenta y ya entraste desde este telefono, te mandamos un codigo al correo confirmado."
                    + " Revisa tambien la carpeta de no deseados.";

    private CU09PedirClaveOlvidada pedidoDeClave;
    private CU09ConfirmarClaveOlvidada confirmacionDeClave;
    private HttpServletRequest peticionActual;

    @Autowired
    void conClaveOlvidada(
            CU09PedirClaveOlvidada pedir, CU09ConfirmarClaveOlvidada confirmar, HttpServletRequest peticion) {
        this.pedidoDeClave = pedir;
        this.confirmacionDeClave = confirmar;
        this.peticionActual = peticion;
    }

    @Override
    @Publico("CU-09 §4: quien olvido su clave no tiene sesion; la respuesta no dice si la cuenta existe")
    public ResponseEntity<SalidaPedidoDeClaveOlvidada> pedirClaveOlvidada(EntradaPedidoDeClaveOlvidada cuerpo) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-09", "clave-olvidada-pedir");
        var recibido = pedidoDeClave.solicitar(
                new CU09PedirClaveOlvidada.Pedido(
                        cuerpo.getPedidoId(), identificador(cuerpo), cuerpo.getHuellaDispositivo()),
                origenDelPedido());
        return ResponseEntity.accepted()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SalidaPedidoDeClaveOlvidada(
                        MENSAJE, recibido.vigenciaSegundos(), recibido.esperaParaReenviarSegundos()));
    }

    @Override
    @Publico("CU-09 §4: la credencial es el codigo de un solo uso del correo confirmado; no hay sesion todavia")
    public ResponseEntity<SalidaConfirmacionDeClaveOlvidada> confirmarClaveOlvidada(
            EntradaConfirmacionDeClaveOlvidada cuerpo) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-09", "clave-olvidada-confirmar");
        var resultado = confirmacionDeClave.confirmar(
                new CU09ConfirmarClaveOlvidada.Entrada(
                        cuerpo.getPedidoId(), cuerpo.getCodigo(), cuerpo.getClaveNueva()),
                origenDelPedido());
        if (!resultado.exito()) {
            throw resultado.rechazo();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SalidaConfirmacionDeClaveOlvidada(resultado.sesionesCerradas(), resultado.retirosDesde()));
    }

    /** Exactamente uno, como en el ingreso: ninguno o los dos es una entrada mal formada (400 AP-VAL-02). */
    private static String identificador(EntradaPedidoDeClaveOlvidada cuerpo) {
        boolean hayTelefono = cuerpo.getTelefonoE164() != null;
        boolean hayCorreo = cuerpo.getCorreo() != null && !cuerpo.getCorreo().isBlank();
        if (hayTelefono == hayCorreo) {
            throw new ConstraintViolationException("telefonoE164 o correo, exactamente uno", Set.of());
        }
        return hayTelefono ? cuerpo.getTelefonoE164() : cuerpo.getCorreo();
    }

    protected final InvitacionesDeCuenta.Origen origenDelPedido() {
        return new InvitacionesDeCuenta.Origen(
                Optional.ofNullable(peticionActual.getRemoteAddr()).orElse("0.0.0.0"),
                Optional.ofNullable(peticionActual.getHeader("User-Agent")).orElse("desconocido"),
                new Traza(bo.aportaya.plataforma.web.traza.Traza.actual()));
    }
}
