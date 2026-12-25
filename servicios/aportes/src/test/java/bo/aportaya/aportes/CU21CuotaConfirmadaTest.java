package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.aportes.IdentidadDeEnsayo.Evidencia;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConfirmacionDePago;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada;
import bo.aportaya.aportes.dominio.ActoConfirmado;
import bo.aportaya.aportes.dominio.LigaduraDePago;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * CU-21 · pagar la cuota con saldo pide siempre el segundo factor. El servicio entero, por HTTP, con el rol real de la base
 * ({@code svc_aportes}) y el verificador real de la firma. {@code identidad} y {@code grupos} son dobles declarados.
 */
@SpringBootTest(
        properties = {
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_aportes",
            "spring.datasource.hikari.minimum-idle=1"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CU21CuotaConfirmadaTest extends BaseDeAportes {

    private static final IdentidadDeEnsayo identidad = new IdentidadDeEnsayo();
    private static final ObjectMapper JSON = new ObjectMapper();

    @DynamicPropertySource
    static void entorno(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", identidad::jwks);
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("APORTES_WEBHOOK_SECRETO", () -> "secreto-webhook-solo-para-el-arranque-de-prueba");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Datos datos;

    @Autowired
    private PlatformTransactionManager transacciones;

    @Autowired
    private CU21PagarConSaldo cobro;

    @MockitoBean
    private HechosDeGrupos grupos;

    /** Doble: siempre le alcanza. Lo del saldo se prueba en {@link CU21SaldoInsuficienteTest}. */
    @MockitoBean
    private bo.aportaya.aportes.aplicacion.SaldoDeQuienPaga saldo;

    @Autowired
    private bo.aportaya.aportes.aplicacion.SaldoParaLaCuota saldos;

    private final UUID billetera = UUID.randomUUID();
    private UUID persona;
    private UUID obligacion;

    @BeforeEach
    void cuotaDeCien() {
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, true)));
        when(saldo.disponible(any()))
                .thenReturn(Optional.of(bo.aportaya.plataforma.dominio.Dinero.de(
                        "1000.00", bo.aportaya.plataforma.dominio.Moneda.BOB)));
        persona = fixtura.usuario();
        obligacion = fixtura.obligacion(persona, "100.00", 10).id();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Http(int estado, JsonNode json) {
        String codigo() {
            return json.path("codigo").asText();
        }
    }

    private Http pagar(UUID clave, String evidencia) {
        return enviar(
                clave,
                evidencia == null
                        ? null
                        : "{\"cuentaBilleteraId\":\"" + billetera + "\",\"evidenciaMfa\":\"" + evidencia + "\"}");
    }

    private Http enviar(UUID clave, String cuerpo) {
        try {
            var pedido = post("/aportes/obligaciones/{id}/pago-con-saldo", obligacion)
                    .with(Sesiones.de(persona, "PARTICIPANTE", "BILLETERA_OPERAR"))
                    .header("Idempotency-Key", clave.toString())
                    .contentType("application/json");
            if (cuerpo != null) {
                pedido.content(cuerpo);
            }
            var r = mvc.perform(pedido).andReturn().getResponse();
            return new Http(r.getStatus(), JSON.readTree(r.getContentAsString()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String huella(UUID cuenta, UUID cuota, String importe, UUID clave) {
        return new LigaduraDePago(
                        ActoConfirmado.PAGO_CUOTA, cuenta, cuota, Dinero.de(importe, Moneda.BOB), clave.toString())
                .huella();
    }

    private String confirmada(UUID clave) {
        return identidad.firmar(Evidencia.de(persona, huella(billetera, obligacion, "100.00", clave)));
    }

    private int pagos() {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }

    @Test
    @DisplayName(
            "Dada una cuota de Bs 100 · Cuando la persona confirma el pago con su segundo factor · Entonces se cobra una vez · Y repetir la misma clave, sin confirmacion o con una nueva, devuelve el mismo pago")
    void confirmadaSeCobraUnaVez() {
        UUID clave = UUID.randomUUID();

        var pagada = pagar(clave, confirmada(clave));

        assertThat(pagada.estado()).as(pagada.json().toString()).isEqualTo(201);
        assertThat(pagada.json().path("estadoPago").asText()).isEqualTo("EN_PROCESO");
        for (String otra : new String[] {null, confirmada(clave), "cualquier-cosa"}) {
            var repetida = pagar(clave, otra);
            assertThat(repetida.estado()).as(repetida.json().toString()).isEqualTo(200);
            assertThat(repetida.json().path("pagoId")).isEqualTo(pagada.json().path("pagoId"));
        }
        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · sin confirmar AP-CU21-13; vencida, ajena o de otra cosa AP-CU21-14: no se cobra nada")
    void sinConfirmar() {
        UUID clave = UUID.randomUUID();
        String buena = huella(billetera, obligacion, "100.00", clave);
        assertThat(pagar(clave, null).codigo()).isEqualTo("AP-CU21-13");
        var malas = new LinkedHashMap<String, Evidencia>();
        malas.put("vencida", new Evidencia(persona, "PAGO_CUOTA", "aportaya-aportes", "mfa", buena, -1));
        malas.put(
                "de otra persona",
                new Evidencia(UUID.randomUUID(), "PAGO_CUOTA", "aportaya-aportes", "mfa", buena, 300));
        malas.put("de otro acto", new Evidencia(persona, "COMPRA", "aportaya-aportes", "mfa", buena, 300));
        malas.put(
                "para otro servicio",
                new Evidencia(persona, "PAGO_CUOTA", "aportaya-nucleo-financiero", "mfa", buena, 300));
        malas.put("sin segundo factor", new Evidencia(persona, "PAGO_CUOTA", "aportaya-aportes", "pwd", buena, 300));
        malas.put("sin ligar", Evidencia.de(persona, null));
        malas.put("otro importe", Evidencia.de(persona, huella(billetera, obligacion, "1.00", clave)));
        malas.put("otra cuota", Evidencia.de(persona, huella(billetera, UUID.randomUUID(), "100.00", clave)));
        malas.put("otra billetera", Evidencia.de(persona, huella(UUID.randomUUID(), obligacion, "100.00", clave)));
        malas.put("otra clave", Evidencia.de(persona, huella(billetera, obligacion, "100.00", UUID.randomUUID())));

        malas.forEach(
                (cual, mala) -> assertThat(pagar(clave, identidad.firmar(mala)).codigo())
                        .as(cual)
                        .isEqualTo("AP-CU21-14"));
        assertThat(pagar(clave, "inventada").codigo()).isEqualTo("AP-CU21-14");
        assertThat(enviar(clave, "{}").codigo()).as("la app anterior").isEqualTo("AP-CU21-13");
        assertThat(enviar(clave, "{\"cuentaBilleteraId\":\"" + billetera + "\"}")
                        .codigo())
                .as("a medias")
                .isEqualTo("AP-CU21-14");
        assertThat(pagos()).isZero();
    }

    @Test
    @DisplayName("rechaza · si lo que se debe cambio despues de confirmar, no se cobra otro importe (AP-CU21-14)")
    void cambioElPendiente() {
        UUID clave = UUID.randomUUID();
        String porCien = confirmada(clave);
        transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        "parcial-" + clave,
                        obligacion,
                        Dinero.de("30.00", Moneda.BOB),
                        Dinero.cero(Moneda.BOB),
                        "BILLETERA_MOVIL",
                        "ref-" + clave,
                        Optional.empty(),
                        true),
                contextoDe(persona)));

        assertThat(pagar(clave, porCien).codigo()).isEqualTo("AP-CU21-14");
        assertThat(pagos()).isEqualTo(1);

        var porSetenta =
                pagar(clave, identidad.firmar(Evidencia.de(persona, huella(billetera, obligacion, "70.00", clave))));
        assertThat(porSetenta.estado()).as(porSetenta.json().toString()).isEqualTo(201);
    }

    @Test
    @DisplayName("concurrencia · seis envios de la misma cuota confirmada: un solo pago, y los seis lo ven")
    void seisALaVez() throws Exception {
        UUID clave = UUID.randomUUID();
        String evidencia = confirmada(clave);
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 6; i++) {
            tareas.add(() -> pagar(clave, evidencia));
        }
        var vistos = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().json().toString()).isIn(200, 201);
                vistos.add(f.get().json().path("pagoId").asText());
            }
        }
        assertThat(vistos).hasSize(6).containsOnly(vistos.get(0));
        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · con el interruptor apagado se admite que falte, nunca una confirmacion que no vale")
    void enConvivencia() {
        var apagado = new PagarCuotaConfirmada(
                datos,
                transacciones,
                new ObligacionRepositorio(),
                new PagoRepositorio(),
                cobro,
                new ConfirmacionDePago(
                        (usuario, evidencia, pago) -> Optional.empty(), false, new SimpleMeterRegistry()),
                saldos);
        var ctx = contextoDe(persona);
        var mala = Optional.of(new ConfirmacionDePago.Presentada(billetera, "inventada"));

        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                        () -> apagado.pagar("sin-1", obligacion, mala, true, Optional.empty(), ctx)))
                .hasMessageContaining("no vale para esto");
        assertThat(apagado.pagar("sin-1", obligacion, Optional.empty(), true, Optional.empty(), ctx)
                        .estadoPago())
                .isEqualTo("EN_PROCESO");
        assertThat(pagos()).isEqualTo(1);
    }
}
