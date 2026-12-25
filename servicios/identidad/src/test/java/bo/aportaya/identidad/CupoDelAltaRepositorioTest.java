package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;

/** Condicion 158 · el codigo del alta contra el cupo comun, con la aplicacion y la base reales. */
@TestPropertySource(
        properties = {"aportaya.identidad.sin-enumeracion.piso-ms=0", "aportaya.piloto.max-personas=1000000"})
class CupoDelAltaRepositorioTest extends BaseDeCorreoDelAlta {

    @TestBean
    private RepartoDeCorreos reparto;

    static RepartoDeCorreos reparto() {
        return PiezasDeOperador.reparto(30, 5, 5, 5, 5, 5, 20);
    }

    private final ContextoSesion contexto = contexto();

    @BeforeEach
    void vaciar() {
        dsl.execute("DELETE FROM identidad.envio_de_correo");
    }

    private static String nuevo() {
        return "alta-" + UUID.randomUUID() + "@example.com";
    }

    private String pedir(String destino, String ip) {
        try {
            solicitar.ejecutar(destino, UUID.randomUUID(), ip, "prueba", contexto);
            return "SALE";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    @Test
    @DisplayName("limite · 600 pedidos con correos distintos desde una red se cortan en el tope de la red")
    void unaRed() {
        int salen = 0;
        for (int i = 0; i < 600; i++) {
            String respuesta = pedir(nuevo(), "203.0.113.7");
            assertThat(respuesta).isEqualTo(i < 20 ? "SALE" : "AP-CU01-15");
            salen += "SALE".equals(respuesta) ? 1 : 0;
        }
        assertThat(salen).isEqualTo(20);
        assertThat(pedir(nuevo(), "203.0.113.8")).as("otra red sigue pudiendo").isEqualTo("SALE");
    }

    @Test
    @DisplayName("limite · repartidos en muchas redes se cortan en el tope del alta, y el rechazo dice desde cuando")
    void muchasRedes() {
        for (int i = 0; i < 200; i++) {
            assertThat(pedir(nuevo(), "198.51.100." + i)).isEqualTo(i < 30 ? "SALE" : "AP-CU01-16");
        }
        try {
            solicitar.ejecutar(nuevo(), UUID.randomUUID(), "192.0.2.1", "prueba", contexto);
            throw new AssertionError("tenia que rechazar");
        } catch (ErrorDeNegocio rechazo) {
            assertThat(OffsetDateTime.parse((String) rechazo.detalle().get("desde")))
                    .isAfter(OffsetDateTime.now().plusHours(23));
        }
    }

    @Test
    @DisplayName(
            "rechaza · con el tope lleno la respuesta es la misma tenga o no cuenta el correo, y uno con cuenta tambien cuenta")
    void noDiceQuienTieneCuenta() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String conCuenta = "concuenta-" + sufijo + "@example.com";
        var emitida = solicitar.ejecutar(conCuenta, UUID.randomUUID(), "192.0.2.50", "prueba", contexto);
        confirmar.ejecutar(emitida.verificacionId(), conCuenta, codigoEntregado.get(), "127.0.0.1", "prueba", contexto);
        var cuenta = registrar.ejecutar(entrada(conCuenta, emitida.verificacionId(), sufijo), contexto);
        envejecerEmisionesDe(cuenta.usuarioId());

        // El ultimo lugar de la red lo ocupa el correo con cuenta, aunque a ese no se le mande nada.
        for (int i = 0; i < 19; i++) {
            assertThat(pedir(nuevo(), "203.0.113.20")).isEqualTo("SALE");
        }
        assertThat(pedir(conCuenta, "203.0.113.20")).isEqualTo("SALE");
        assertThat(pedir(nuevo(), "203.0.113.20")).isEqualTo("AP-CU01-15");

        dsl.execute(
                "UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '2 days' WHERE usuario_id IS NULL");
        assertThat(pedir(conCuenta, "203.0.113.20")).isEqualTo("AP-CU01-15");
    }

    @Test
    @DisplayName("compensa · si el proveedor rechaza los envios, el cupo no queda gastado")
    void elProveedorCaido() {
        doThrow(new IllegalStateException("proveedor caido")).when(correo).enviarCodigo(any(), any(), any());
        for (int i = 0; i < 40; i++) {
            assertThat(pedir(nuevo(), "203.0.113.30")).isEqualTo("AP-CU01-07");
        }
        org.mockito.Mockito.doNothing().when(correo).enviarCodigo(any(), any(), any());
        assertThat(pedir(nuevo(), "203.0.113.30")).isEqualTo("SALE");
    }
}
