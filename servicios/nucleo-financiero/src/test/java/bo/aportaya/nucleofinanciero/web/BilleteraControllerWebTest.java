package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SesionDeCargo;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El contrato HTTP de {@code /billetera}: la superficie con mas dinero del sistema.
 *
 * <p>Once operaciones y tres permisos distintos, y esa reparticion es la que se fija
 * aca. Operar la billetera propia, autorizar un reverso y bloquear por orden de
 * autoridad son tres cosas que <b>no</b> puede hacer la misma persona con el mismo
 * permiso; que el codigo lo declare no sirve de nada si nadie comprueba que se cumple
 * cuando entra una peticion.
 *
 * <p>Y una que solo existe en este nivel: el extracto de <b>otro</b> se autoriza con un
 * permiso que viene <b>en el token</b>, no en el cuerpo. Un cliente que pudiera pedir
 * «delegado: true» leeria la billetera de cualquiera.
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class BilleteraControllerWebTest {
    private static final UUID CUENTA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000001");
    private static final UUID TRANSACCION = UUID.fromString("eeeeeeee-0000-4000-8000-000000000002");
    private static final String CLAVE = "eeeeeeee-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    // EJEC10: la lectura de un retiro por id tiene su propia prueba (RetiroPorIdWebTest).
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro consultarRetiroPorId;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga consultarRecargaPorId;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas bandejaDeRecargasMock;

    @MockitoBean
    private ConsultarSaldo saldos;

    @MockitoBean
    private CU10RecargarSaldo cu10;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor recargas;

    @MockitoBean
    private CU11RetirarSaldo cu11;

    @MockitoBean
    private ConsultarMovimientosBilletera consultasDeMovimientos;

    @MockitoBean
    private CU13RetenerSaldo cu13;

    @MockitoBean
    private CU14ReversarTransaccion cu14;

    @MockitoBean
    private CU15EmitirExtracto cu15;

    @MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera interesEnLaBilletera;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso rechazarReverso;

    @MockitoBean
    private CU17BloquearPorAutoridad cu17;

    @MockitoBean
    private MovimientosDeLaBilletera movimientos;

    @MockitoBean
    private CotizadorDeComision cotizador;

    @MockitoBean
    private SegundoFactor segundoFactor;

    // El controlador delega recargas y retiros en FondeoDeLaBilletera: se usa el real, con sus colaboradores
    // doblados, para que "acreditar" siga probando el camino HTTP de punta a punta.
    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion cotizaciones;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CuentaPropia cuentaPropia;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.OrdenesExistentes existentes;

    @MockitoBean
    private QrDeLaBilletera qrDeLaBilletera;

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName("reclamar un cobro · sin sesion 401; sin BILLETERA_VER 403")
    void reclamarUnCobro() throws Exception {
        String cuerpo = "{\"motivo\":\"No reconozco ese cobro, esa plata era mia\"}";
        mvc.perform(post("/billetera/restituciones/{reversoId}/reclamo", TRANSACCION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/billetera/restituciones/{reversoId}/reclamo", TRANSACCION)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
    }

    @Nested
    @DisplayName("Tres operaciones, tres permisos — y ninguno sirve para el otro")
    class SeparacionDePermisos {
        @Test
        @DisplayName("pedir un reverso exige REVERSO_SOLICITAR: operar la billetera no alcanza")
        void reversarNoSeHaceConElPermisoDeOperar() throws Exception {
            mvc.perform(
                            post("/billetera/reversos")
                                    .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR", "BILLETERA_VER"))
                                    .header("Idempotency-Key", CLAVE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            """
                                    {"transaccionOriginalId":"eeeeeeee-0000-4000-8000-000000000002",
                                     "tipo":"ERROR_OPERATIVO",
                                     "motivo":"El proveedor cobro dos veces la misma orden"}
                                    """))
                    .andExpect(status().isForbidden());
            // Un reverso mueve dinero al reves. Que lo pueda pedir cualquiera que opera
            // su billetera convertiria el permiso de operar en el de deshacer.
            verifyNoInteractions(cu14);
        }

        @Test
        @DisplayName("bloquear por autoridad exige BLOQUEO_AUTORIDAD_REGISTRAR, no operar ni reversar")
        void bloquearEsDeCumplimiento() throws Exception {
            mvc.perform(post("/billetera/bloqueos")
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR", "REVERSO_AUTORIZAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu17);
        }

        @Test
        @DisplayName("acreditar una recarga NO lo hace quien la pide: el permiso de operar su billetera no alcanza")
        void acreditarNoSeHaceConElPermisoDeOperar() throws Exception {
            mvc.perform(post("/billetera/recargas/{id}/acreditacion", TRANSACCION)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR", "BILLETERA_VER"))
                            .header("Idempotency-Key", CLAVE))
                    .andExpect(status().isForbidden());
            // Acreditarse a uno mismo lo que acaba de pedir es fabricarse saldo (91.3).
            verifyNoInteractions(cu10);
            verifyNoInteractions(recargas);
        }

        @ParameterizedTest(name = "403: {0} no acredita una recarga")
        @ValueSource(strings = {"CONTABILIDAD", "ADMIN_PLATAFORMA", "SUPER_ADMIN", "AUDITOR_INTERNO"})
        @DisplayName("quien concilia la custodia no acredita lo que despues concilia")
        void otrosCargosNoAcreditan(String cargo) throws Exception {
            mvc.perform(post("/billetera/recargas/{id}/acreditacion", TRANSACCION)
                            .with(SesionDeCargo.de(cargo))
                            .header("Idempotency-Key", CLAVE))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(recargas);
        }

        @Test
        @DisplayName("con lo que la siembra le da a TESORERIA, acreditar pasa: confirma que la plata llego")
        void acreditarConTesoreria() throws Exception {
            // H3.S2.M3: tesoreria fuerza la consulta al banco; el banco decide si se acredita.
            when(recargas.forzarConsulta(any(), any()))
                    .thenReturn(new CU10RecargarSaldo.SalidaAcreditacion(TRANSACCION, TRANSACCION, bob("200.00")));

            mvc.perform(post("/billetera/recargas/{id}/acreditacion", TRANSACCION)
                            .with(SesionDeCargo.de("TESORERIA"))
                            .header("Idempotency-Key", CLAVE))
                    .andExpect(status().isOk());
            verify(recargas).forzarConsulta(any(), any());
        }

        @Test
        @DisplayName("con REVERSO_SOLICITAR, solicitar el reverso pasa y responde 201 sin mover saldo")
        void solicitarConSuPermiso() throws Exception {
            when(cu14.solicitar(any(), any(), any()))
                    .thenReturn(new CU14ReversarTransaccion.SalidaSolicitud(TRANSACCION, "SOLICITADA"));
            mvc.perform(
                            post("/billetera/reversos")
                                    .with(Sesiones.enSesion(
                                            Sesiones.USUARIO, UUID.randomUUID(), "CONTABILIDAD", "REVERSO_SOLICITAR"))
                                    .header("Idempotency-Key", CLAVE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            """
                                    {"transaccionOriginalId":"eeeeeeee-0000-4000-8000-000000000002",
                                     "tipo":"ERROR_OPERATIVO",
                                     "motivo":"El proveedor cobro dos veces la misma orden"}
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.estado").value("SOLICITADA"));
            verify(cu14, org.mockito.Mockito.never()).autorizar(any(), any(), any());
        }
    }

    @Nested
    @DisplayName("GET /billetera/{cuentaId}/extracto — el extracto de otro")
    class Extracto {
        private static CU15EmitirExtracto.SalidaExtracto salida() {
            return new CU15EmitirExtracto.SalidaExtracto(
                    CUENTA,
                    bo.aportaya.nucleofinanciero.dominio.Extracto.componer(
                            LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), bob("1234.56"), java.util.List.of()),
                    bob("1234.56"),
                    "0f".repeat(32),
                    true,
                    null,
                    true);
        }

        private org.springframework.test.web.servlet.ResultActions pedir(
                org.springframework.test.web.servlet.request.RequestPostProcessor sesion) throws Exception {
            return mvc.perform(get("/billetera/{id}/extracto", CUENTA)
                    .param("desde", "2026-03-01")
                    .param("hasta", "2026-03-31")
                    .with(sesion));
        }

        @Test
        @DisplayName("sin BILLETERA_VER_TERCEROS en el token, la peticion NO se marca como delegada")
        void sinElPermisoDelegadoNoEsDelegada() throws Exception {
            when(cu15.emitir(any(), any())).thenReturn(salida());
            pedir(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")).andExpect(status().isOk());
            var capturada = ArgumentCaptor.forClass(CU15EmitirExtracto.EntradaExtracto.class);
            verify(cu15).emitir(capturada.capture(), any());
            org.assertj.core.api.Assertions.assertThat(capturada.getValue().tienePermisoDelegado())
                    .as("una sesion sin el permiso de terceros no puede pedir el extracto de otro")
                    .isFalse();
        }

        @Test
        @DisplayName("con BILLETERA_VER_TERCEROS en el token, si — y el permiso sale del TOKEN")
        void elPermisoDelegadoSaleDelToken() throws Exception {
            when(cu15.emitir(any(), any())).thenReturn(salida());
            pedir(Sesiones.como("SOPORTE", "BILLETERA_VER", "BILLETERA_VER_TERCEROS"))
                    .andExpect(status().isOk());
            var capturada = ArgumentCaptor.forClass(CU15EmitirExtracto.EntradaExtracto.class);
            verify(cu15).emitir(capturada.capture(), any());
            org.assertj.core.api.Assertions.assertThat(capturada.getValue().tienePermisoDelegado())
                    .isTrue();
        }

        @Test
        @DisplayName("400: un rango de fechas que no son fechas")
        void fechasInvalidas() throws Exception {
            mvc.perform(get("/billetera/{id}/extracto", CUENTA)
                            .param("desde", "el-mes-pasado")
                            .param("hasta", "2026-03-31")
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu15);
        }

        @Test
        @DisplayName("400: falta el rango, que el contrato exige")
        void faltaElRango() throws Exception {
            mvc.perform(get("/billetera/{id}/extracto", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu15);
        }
    }
}
