package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro;
import bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiCuenta;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CORR-A H2 · «Mi cuenta de cobro» y su validacion SIMULADA de TEST: contrato HTTP y matriz negativa (sin token, sin
 * permiso, otra persona, ambiente sin doble). Lo que hace el caso de uso contra la base va en
 * {@code CU18VerificacionDePruebaTest}.
 */
@PruebaWeb(CuentasBancariasController.class)
class CuentaDeCobroWebTest {

    private static final UUID CUENTA = UUID.fromString("c0000000-0000-4000-8000-0000000000aa");
    private static final OffsetDateTime DESDE = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar porVerificar;

    @MockitoBean
    private ConsultarMiCuentaDeCobro miCuenta;

    @MockitoBean
    private VerificacionDeCuentaDePrueba prueba;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir porDecidir;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada confirmadas;

    @MockitoBean
    private CU18RegistrarCuentaDestino cu18;

    @MockitoBean
    private CU18VerificarPorOperador porOperador;

    @MockitoBean
    private TitularDeLaBilletera titular;

    @Nested
    @DisplayName("GET /cuentas-bancarias/mia")
    class Mia {

        @Test
        @DisplayName("CORR-A H2 · sin token 401; un operador sin BILLETERA_OPERAR 403; nada se consulta")
        void negativos() throws Exception {
            mvc.perform(get("/cuentas-bancarias/mia")).andExpect(status().isUnauthorized());
            mvc.perform(get("/cuentas-bancarias/mia").with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR")))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(miCuenta);
        }

        @Test
        @DisplayName("CORR-A H2 · sin cuenta todavia: 200 con cuenta nula, no 404")
        void sinCuenta() throws Exception {
            when(miCuenta.ver(anyString(), any())).thenReturn(Optional.empty());
            mvc.perform(get("/cuentas-bancarias/mia").with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cuenta").doesNotExist());
        }

        @Test
        @DisplayName("CORR-A H2 · la cuenta va SOLO enmascarada: ni numero, ni titular, ni documento")
        void soloEnmascarada() throws Exception {
            when(miCuenta.ver(anyString(), any()))
                    .thenReturn(Optional.of(new MiCuenta(CUENTA, "****4321", "Banco Uno", "VERIFICADA", "BOB", DESDE)));
            mvc.perform(get("/cuentas-bancarias/mia").with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cuenta.cuentaId").value(CUENTA.toString()))
                    .andExpect(jsonPath("$.cuenta.numeroEnmascarado").value("****4321"))
                    .andExpect(jsonPath("$.cuenta.estado").value("VERIFICADA"))
                    .andExpect(jsonPath("$.cuenta.moneda").value("BOB"))
                    .andExpect(jsonPath("$.cuenta.disponibleDesde").exists())
                    .andExpect(jsonPath("$.cuenta.numero").doesNotExist())
                    .andExpect(jsonPath("$.cuenta.numeroCuenta").doesNotExist())
                    .andExpect(jsonPath("$.cuenta.titularNombre").doesNotExist())
                    .andExpect(jsonPath("$.cuenta.titularDocumento").doesNotExist());
        }
    }

    @Nested
    @DisplayName("POST /cuentas-bancarias/{cuentaId}/verificacion-de-prueba")
    class VerificacionDePrueba {

        private org.springframework.test.web.servlet.ResultActions validar() throws Exception {
            return mvc.perform(post("/cuentas-bancarias/" + CUENTA + "/verificacion-de-prueba")
                    .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")));
        }

        @Test
        @DisplayName("CORR-A H2 · sin token 401; sin BILLETERA_OPERAR 403; nada se valida")
        void negativos() throws Exception {
            mvc.perform(post("/cuentas-bancarias/" + CUENTA + "/verificacion-de-prueba"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/cuentas-bancarias/" + CUENTA + "/verificacion-de-prueba")
                            .with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR")))
                    .andExpect(status().isForbidden());
            verify(prueba, never()).verificar(any(), any());
        }

        @Test
        @DisplayName("CORR-A H2 · un ambiente sin el doble (produccion) responde 404 como una ruta inexistente")
        void sinDobleNoExiste() throws Exception {
            when(prueba.disponible()).thenReturn(false);
            validar()
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
            verify(prueba, never()).verificar(any(), any());
        }

        @Test
        @DisplayName("CORR-A H2 · la cuenta de otra persona: 422 AP-CU18-01")
        void otraPersona() throws Exception {
            when(prueba.disponible()).thenReturn(true);
            when(prueba.verificar(eq(CUENTA), any()))
                    .thenThrow(
                            new ErrorDeNegocio(CodigoError.de(18, 1), "Esa cuenta no es de quien la esta validando."));
            validar()
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("AP-CU18-01"));
        }

        @Test
        @DisplayName("CORR-A H2 · una cuenta que no existe: 422 AP-CU18-04")
        void inexistente() throws Exception {
            when(prueba.disponible()).thenReturn(true);
            when(prueba.verificar(eq(CUENTA), any()))
                    .thenThrow(new ErrorDeNegocio(CodigoError.de(18, 4), "Esa cuenta no existe."));
            validar()
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("AP-CU18-04"));
        }

        @Test
        @DisplayName("CORR-A H2 · validada: VERIFICADA con el fin del enfriamiento y solo el enmascarado")
        void verificada() throws Exception {
            when(prueba.disponible()).thenReturn(true);
            when(prueba.verificar(eq(CUENTA), any()))
                    .thenReturn(new VerificacionDeCuentaDePrueba.Salida(CUENTA, "****4321", "VERIFICADA", DESDE, true));
            validar()
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("VERIFICADA"))
                    .andExpect(jsonPath("$.numeroEnmascarado").value("****4321"))
                    .andExpect(jsonPath("$.disponibleDesde").exists())
                    .andExpect(jsonPath("$.esNueva").value(true))
                    .andExpect(jsonPath("$.numeroCuenta").doesNotExist());
        }

        @Test
        @DisplayName("CORR-A H2 · rechazada por el doble: RECHAZADA, sin fecha de disponibilidad")
        void rechazada() throws Exception {
            when(prueba.disponible()).thenReturn(true);
            when(prueba.verificar(eq(CUENTA), any()))
                    .thenReturn(new VerificacionDeCuentaDePrueba.Salida(CUENTA, "****0000", "RECHAZADA", null, true));
            validar()
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                    .andExpect(jsonPath("$.disponibleDesde").doesNotExist());
        }
    }
}
