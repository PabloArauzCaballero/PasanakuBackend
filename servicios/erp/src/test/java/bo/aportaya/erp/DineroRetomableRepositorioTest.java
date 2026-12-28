package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.SalidaFactura;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El pago a un proveedor y el cobro de una cuenta, con erp muerto a mitad: el reintento espera el plazo corto de la reserva,
 * mira lo que ya hay y nunca mueve dinero dos veces (ADR-046, R-CTB-11 y R-CTB-54). El servicio entero, con su filtro y su base.
 */
@SpringBootTest(
        properties = {
            "ERP_SERVICIO_CLAVE=",
            "ARCHIVOS_URL=http://localhost:1",
            "ARCHIVOS_USUARIO=prueba",
            "ARCHIVOS_CLAVE=prueba-sin-almacen"
        })
@AutoConfigureMockMvc
class DineroRetomableRepositorioTest extends EscenarioDeFactura {

    enum Operacion {
        COBRO,
        PAGO
    }

    private record Pedido(String ruta, String cuerpo, UUID persona, String permiso, String cuantos, UUID documento) {}

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    private Pedido pedido(Operacion operacion) {
        if (operacion == Operacion.PAGO) {
            SalidaFactura factura = aprobada(factura("300.00", LocalDate.of(anio, 2, 1)));
            return new Pedido(
                    "/erp/facturas-de-proveedor/" + factura.facturaId() + "/pagos",
                    "{\"monto\":\"100.00\",\"moneda\":\"BOB\",\"formaPago\":\"TRANSFERENCIA\",\"numeroComprobante\":\"%s\"}"
                            .formatted(comprobante()),
                    tesoreria.usuarioId(),
                    "CONTABILIDAD_ERP_PAGAR",
                    "SELECT count(*)::int FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?",
                    factura.facturaId());
        }
        UUID cuenta = transaccion.execute(t -> cobroCU.abrir(
                new bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta(
                        "OTRO", UUID.randomUUID(), null, new java.math.BigDecimal("300.00"), "BOB", LocalDate.now()),
                cargador));
        return new Pedido(
                "/erp/cuentas-por-cobrar/" + cuenta + "/cobros",
                "{\"monto\":\"100.00\",\"formaCobro\":\"TRANSFERENCIA\"}",
                tesoreria.usuarioId(),
                "CONTABILIDAD_ERP_COBRAR",
                "SELECT count(*)::int FROM erp.cobro_cuenta_por_cobrar WHERE cuenta_por_cobrar_id = ?",
                cuenta);
    }

    private MockHttpServletResponse enviar(Pedido p, UUID clave) throws Exception {
        return mvc.perform(post(p.ruta())
                        .with(Sesiones.de(p.persona(), "TESORERIA", p.permiso()))
                        .header("Idempotency-Key", clave.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(p.cuerpo()))
                .andReturn()
                .getResponse();
    }

    /** Deja la reserva como la deja un proceso que muere antes de guardar la respuesta. */
    private void sinRespuesta(UUID clave) {
        dslFixtura.execute(
                """
                UPDATE erp.respuesta_idempotente SET codigo_http = 202, cuerpo_respuesta = '{}',
                       registrada_en = now(), expira_en = now() + interval '1 minute'
                 WHERE clave_idempotencia = ?
                """,
                clave.toString());
    }

    private void vence(UUID clave) {
        dslFixtura.execute(
                """
                UPDATE erp.respuesta_idempotente
                   SET registrada_en = now() - interval '2 minutes', expira_en = now() - interval '1 second'
                 WHERE clave_idempotencia = ?
                """,
                clave.toString());
    }

    @ParameterizedTest
    @EnumSource(Operacion.class)
    @DisplayName(
            "reintento · muere despues de mover el dinero: espera el plazo y contesta lo mismo, sin moverlo otra vez")
    void despuesDelEfecto(Operacion operacion) throws Exception {
        var p = pedido(operacion);
        UUID clave = UUID.randomUUID();
        var original = enviar(p, clave);
        assertThat(original.getStatus()).as(original.getContentAsString()).isBetween(200, 201);
        sinRespuesta(clave);

        assertThat(enviar(p, clave).getContentAsString()).as("dentro del plazo").contains("AP-CU00-02");
        vence(clave);

        assertThat(enviar(p, clave).getContentAsString()).isEqualTo(original.getContentAsString());
        assertThat(contar(p.cuantos(), p.documento())).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(Operacion.class)
    @DisplayName("reintento · muere antes de mover el dinero: el reintento lo mueve, una vez")
    void antesDelEfecto(Operacion operacion) throws Exception {
        var p = pedido(operacion);
        UUID clave = UUID.randomUUID();
        // Un pedido rechazado deja la reserva hecha y ningun movimiento: es lo que queda si erp muere ahi.
        var sinPermiso = new Pedido(p.ruta(), p.cuerpo(), p.persona(), "OTRO_PERMISO", p.cuantos(), p.documento());
        assertThat(enviar(sinPermiso, clave).getStatus()).isEqualTo(403);
        sinRespuesta(clave);
        assertThat(enviar(p, clave).getStatus()).isEqualTo(409);
        assertThat(contar(p.cuantos(), p.documento())).isZero();
        vence(clave);

        assertThat(enviar(p, clave).getStatus()).isBetween(200, 201);
        enviar(p, clave);
        assertThat(contar(p.cuantos(), p.documento())).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(Operacion.class)
    @DisplayName("concurrencia · vencida la reserva, dos reintentos a la vez: un solo movimiento")
    void dosReintentos(Operacion operacion) throws Exception {
        var p = pedido(operacion);
        UUID clave = UUID.randomUUID();
        enviar(p, clave);
        sinRespuesta(clave);
        vence(clave);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<Integer> uno = () -> enviar(p, clave).getStatus();
            for (var salida : hilos.invokeAll(List.of(uno, uno))) {
                assertThat(salida.get()).isIn(200, 201, 409);
            }
        }
        assertThat(contar(p.cuantos(), p.documento())).isEqualTo(1);
    }
}
