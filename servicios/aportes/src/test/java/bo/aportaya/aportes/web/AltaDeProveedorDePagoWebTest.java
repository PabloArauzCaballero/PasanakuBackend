package bo.aportaya.aportes.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Condicion 129 · el alta de un proveedor de pago con el pedido completo del contrato. Los largos son los de la tabla:
 * lo que no entra es un 400 con su campo, nunca un 500. Datos SINTETICOS.
 */
@PruebaWeb(PagosController.class)
class AltaDeProveedorDePagoWebTest {

    private static final String PEDIDO =
            """
            {"codigo":"PASARELA_X","nombre":"Pasarela de prueba","tipo":"PASARELA",
             "urlBase":"https://pasarela.ejemplo.invalid/v1","referenciaCredenciales":"vault://pagos/pasarela-x",
             "comisionFija":"0.50","comisionPorcentual":"1.2500","prioridad":10,
             "tieneContratoVigente":true,"pruebasCompletas":true,"motivo":"Hace falta otra pasarela"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar resolverPagoSinAplicar;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU19AprobarReembolso aprobarReembolso;

    @MockitoBean
    private ConsultarPlataformaDePagos consultarPlataforma;

    @MockitoBean
    private CU19ReembolsarPago cu19;

    @MockitoBean
    private CU99EnrutarProveedor cu99;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU99ActivarProveedor activacion;

    @MockitoBean
    private CU100RecibirWebhookPasarela cu100;

    /** Decide el permiso con que se da de alta; un cargo sin el, aunque sea de la casa, no entra. */
    private static org.springframework.test.web.servlet.request.RequestPostProcessor sesionDe(String cargo) {
        return "ADMIN_PLATAFORMA".equals(cargo)
                ? Sesiones.como(cargo, "PROVEEDOR_PAGO_REGISTRAR")
                : Sesiones.como(cargo, "PROVEEDORES_ADMINISTRAR");
    }

    private ResultActions alta(String cuerpo) throws Exception {
        return mvc.perform(post("/pagos/proveedores")
                .with(Sesiones.como("ADMIN_PLATAFORMA", "PROVEEDOR_PAGO_REGISTRAR"))
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName("un pedido válido crea el proveedor: 201 y la dirección llega entera al caso de uso")
    void pedidoValido() throws Exception {
        var id = UUID.randomUUID();
        when(cu99.darDeAlta(any(), any())).thenReturn(new CU99EnrutarProveedor.SalidaAlta(id, "PASARELA_X", false));

        alta(PEDIDO)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.proveedorId").value(id.toString()))
                .andExpect(jsonPath("$.activo").value(false));

        var entrada = ArgumentCaptor.forClass(CU99EnrutarProveedor.EntradaAlta.class);
        verify(cu99).darDeAlta(entrada.capture(), any());
        assertThat(entrada.getValue().urlBase()).isEqualTo("https://pasarela.ejemplo.invalid/v1");
        assertThat(entrada.getValue().comisionPorcentual()).isEqualByComparingTo("1.25");
    }

    @Test
    @DisplayName("activar: 200 con el permiso; quien lo dio de alta recibe 422 AP-CU99-08; los demas cargos, 403")
    void activar() throws Exception {
        var id = UUID.randomUUID();
        when(activacion.activar(any(), any()))
                .thenReturn(new CU99EnrutarProveedor.SalidaAlta(id, "PASARELA_X", true))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(99, 8), "Lo tiene que activar otra persona."));

        activarComo("ADMIN_PLATAFORMA", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
        activarComo("ADMIN_PLATAFORMA", id)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU99-08"));
        for (String cargo : new String[] {"TESORERIA", "CONTABILIDAD", "SOPORTE", "AUDITOR_INTERNO"}) {
            activarComo(cargo, id).andExpect(status().isForbidden());
        }
        verify(activacion, times(2)).activar(any(), any());
    }

    private ResultActions activarComo(String cargo, UUID id) throws Exception {
        return mvc.perform(post("/pagos/proveedores/{id}/activacion", id)
                .with(sesionDe(cargo))
                .header("Idempotency-Key", UUID.randomUUID()));
    }

    @ParameterizedTest(name = "{0} de {2} caracteres")
    @DisplayName("lo que no entra en la tabla se rechaza con 400 y su campo, sin llegar al caso de uso")
    @CsvSource({
        "nombre, Pasarela de prueba, 81",
        "urlBase, https://pasarela.ejemplo.invalid/v1, 201",
        "referenciaCredenciales, vault://pagos/pasarela-x, 121",
    })
    void demasiadoLargo(String campo, String valor, int largo) throws Exception {
        String excedido = valor + "a".repeat(largo - valor.length());
        alta(PEDIDO.replace(valor, excedido))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle." + campo).exists());
        verifyNoInteractions(cu99);
    }

    @ParameterizedTest(name = "{0} = {2}")
    @DisplayName("una comisión que la tabla redondearía o no puede guardar se rechaza con 400")
    @CsvSource({
        "comisionPorcentual, 1.2500, 1.2505",
        "comisionPorcentual, 1.2500, 100.000",
        "comisionFija, 0.50, 123456789.00",
    })
    void comisionQueNoEntra(String campo, String valor, String malo) throws Exception {
        alta(PEDIDO.replace(valor, malo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalle." + campo).exists());
        verifyNoInteractions(cu99);
    }

    @Test
    @DisplayName("los que esperan los ve solo quien los puede activar; al que lo pidió se le dice por qué no puede")
    void losQueEsperan() throws Exception {
        var cuando = java.time.OffsetDateTime.parse("2026-12-25T10:00:00Z");
        var id = UUID.randomUUID();
        when(activacion.pendientes(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any()))
                .thenReturn(java.util.List.of(
                        pendiente(id, bo.aportaya.plataforma.pruebas.web.Sesiones.USUARIO, cuando),
                        pendiente(UUID.randomUUID(), UUID.randomUUID(), cuando)));

        mvc.perform(get("/pagos/proveedores/pendientes").param("limite", "1").with(sesionDe("ADMIN_PLATAFORMA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].impedimento").value("LA_PEDISTE"))
                .andExpect(jsonPath("$.items[0].referenciaCredenciales").doesNotExist())
                .andExpect(jsonPath("$.proximoDespuesDeId").value(id.toString()));
        mvc.perform(get("/pagos/proveedores/pendientes")
                        .param("despuesDeId", id.toString())
                        .with(sesionDe("ADMIN_PLATAFORMA")))
                .andExpect(status().isBadRequest());
        for (String cargo : new String[] {"TESORERIA", "SOPORTE", "AUDITOR_INTERNO"}) {
            mvc.perform(get("/pagos/proveedores/pendientes").with(sesionDe(cargo)))
                    .andExpect(status().isForbidden());
        }
    }

    private static bo.aportaya.aportes.dominio.ProveedorQueEspera pendiente(
            UUID id, UUID quien, java.time.OffsetDateTime cuando) {
        return new bo.aportaya.aportes.dominio.ProveedorQueEspera(
                id,
                "PASARELA_X",
                "Pasarela",
                "PASARELA",
                "https://x.test",
                "0.50",
                "1.250",
                true,
                true,
                5,
                quien,
                cuando,
                "Hace falta otra pasarela");
    }

    @Test
    @DisplayName("rechazar exige el mismo permiso que activar y un motivo")
    void rechazar() throws Exception {
        UUID id = UUID.randomUUID();
        when(activacion.rechazar(any(), any(), any()))
                .thenReturn(new CU99EnrutarProveedor.SalidaAlta(id, "PASARELA_X", false));

        rechazarComo("ADMIN_PLATAFORMA", id, "{\"motivo\":\"No hay contrato firmado\"}")
                .andExpect(status().isOk());
        rechazarComo("ADMIN_PLATAFORMA", id, "{\"motivo\":\"no\"}").andExpect(status().isBadRequest());
        rechazarComo("TESORERIA", id, "{\"motivo\":\"No hay contrato firmado\"}")
                .andExpect(status().isForbidden());
        verify(activacion, times(1)).rechazar(any(), any(), any());
    }

    private ResultActions rechazarComo(String cargo, UUID id, String cuerpo) throws Exception {
        return mvc.perform(post("/pagos/proveedores/{id}/rechazo", id)
                .with(sesionDe(cargo))
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType("application/json")
                .content(cuerpo));
    }
}
