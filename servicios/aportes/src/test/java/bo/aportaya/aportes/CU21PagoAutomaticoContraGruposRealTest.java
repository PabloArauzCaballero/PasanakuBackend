package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.infraestructura.clientes.TitularParaCobroPorHttp;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * CU-21 · el pago automatico contra el proceso REAL de {@code grupos}, por HTTP y sobre la misma base (regla 98.8): sin doble
 * del titular. No cubre el token emitido por {@code identidad}, Kong ni el despliegue.
 */
class CU21PagoAutomaticoContraGruposRealTest extends BaseDePagoAutomatico {

    private String permiso = "SERVICIO_APORTES";
    private String base = "";

    @BeforeAll
    static void levantar() throws Exception {
        GruposReal.levantar();
    }

    @AfterAll
    static void apagarTodo() throws Exception {
        GruposReal.apagar();
    }

    @Override
    protected DatosAjenosDelPagoAutomatico ajenos() {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(1000);
        fabrica.setReadTimeout(5000);
        return new TitularParaCobroPorHttp(
                RestClient.builder().requestFactory(fabrica),
                GruposReal.url() + base,
                "+59170000000",
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija(GruposReal.token(UUID.randomUUID(), "PARTICIPANTE", permiso)));
    }

    @Test
    @DisplayName("cuadre · grupos real dice quien es: pide el debito a su nombre, y otra corrida no pide otro")
    void pideElDebito() {
        UUID persona = fixtura.usuario();
        var o = encendida(persona, 0);

        assertThat(correr().pedidas()).isEqualTo(1);
        correr();

        assertThat(pagos(o.id())).isEqualTo(1);
        var pedido = pedidoDeDebito(o.id());
        assertThat(pedido.get("persona", String.class)).isEqualTo(persona.toString());
        assertThat(pedido.get("monto", String.class)).isEqualTo("100.00");
        assertThat(pedido.get("grupo", String.class)).isEqualTo("Grupo de prueba");
        debito(o.id(), elPago(o.id()), true);
        assertThat(cuota(o.id())).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName("rechaza · en grupos la participacion ya es de otra persona, o el periodo se cancelo: no se cobra")
    void noCorresponde() {
        var deOtra = encendida(fixtura.usuario(), 0);
        dslFixtura.execute(
                "UPDATE grupos.participante SET usuario_id = ? WHERE id = ?",
                fixtura.usuario(),
                deOtra.participanteId());
        var cancelada = encendida(fixtura.usuario(), 0);
        dslFixtura.execute("UPDATE grupos.periodo SET estado = 'CANCELADO' WHERE grupo_id = ?", cancelada.grupoId());

        var r = correr();

        assertThat(r.pedidas()).isZero();
        assertThat(r.noCorresponde()).isEqualTo(2);
        assertThat(pagos(deOtra.id()) + pagos(cancelada.id())).isZero();
    }

    @Test
    @DisplayName("rechaza · con otra identidad grupos no contesta: no se cobra y queda contada como sin datos")
    void otraIdentidad() {
        var o = encendida(fixtura.usuario(), 0);
        permiso = "SERVICIO_GARANTIA";

        var r = correr();

        assertThat(r.sinDatos()).isEqualTo(1);
        assertThat(pagos(o.id())).isZero();
    }

    @Test
    @DisplayName("reintento · grupos caido: no se cobra; cuando vuelve, la misma cuota se pide una sola vez")
    void gruposCaido() throws Exception {
        var o = encendida(fixtura.usuario(), 0);

        GruposReal.caer();
        try {
            assertThat(correr().sinDatos()).isEqualTo(1);
            assertThat(pagos(o.id())).isZero();
        } finally {
            GruposReal.prender();
        }

        assertThat(correr().pedidas()).isEqualTo(1);
        assertThat(pagos(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · en grupos la persona se retiro, o el grupo se cancelo con el periodo abierto: no se cobra, y no es una falla")
    void yaNoHayAQuien() {
        var retirada = encendida(fixtura.usuario(), 0);
        dslFixtura.execute(
                "UPDATE grupos.participante SET estado = 'RETIRADO' WHERE id = ?", retirada.participanteId());
        var deGrupoCancelado = encendida(fixtura.usuario(), 0);
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'CANCELADO' WHERE id = ?", deGrupoCancelado.grupoId());

        var r = correr();

        assertThat(r.noCorresponde()).isEqualTo(2);
        assertThat(r.sinDatos() + r.pedidas()).isZero();
        assertThat(pagos(retirada.id()) + pagos(deGrupoCancelado.id())).isZero();
    }

    @Test
    @DisplayName("rechaza · una ruta que grupos no tiene es «sin datos», no «ya no participa»")
    void rutaQueNoExiste() {
        var o = encendida(fixtura.usuario(), 0);
        base = "/version-vieja";

        assertThat(correr().sinDatos()).isEqualTo(1);
        assertThat(pagos(o.id())).isZero();
    }
}
