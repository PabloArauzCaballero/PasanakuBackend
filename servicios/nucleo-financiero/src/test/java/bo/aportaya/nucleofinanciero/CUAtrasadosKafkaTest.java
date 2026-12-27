package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.mensajeria.ReenvioDeAtrasados;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * El recorrido entero: un hecho que tarifas publico hace semanas y ya no esta en Kafka vuelve desde su bandeja y el mayor lo
 * asienta UNA vez. Son reales el servicio con su oyente y su rol, el broker, la base y la herramienta; la bandeja de tarifas es
 * la tabla de verdad, con la carga de su contrato.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.application.name=nucleo-atrasados",
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_nucleo_financiero",
            "aportaya.contabilidad.consumo-de-asientos.habilitado=true"
        })
@ActiveProfiles("test")
@DirtiesContext
class CUAtrasadosKafkaTest extends BaseDeCU24 {

    private static final String TIPO = "tarifas.comision_devengada";
    private static final String MOTIVO = "el consumo estuvo apagado diez dias";

    private final OffsetDateTime desde = OffsetDateTime.parse("2026-11-01T00:00:00Z");
    private String porCobrar;
    private String ingreso;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("CUENTA_PUENTE_CUSTODIA", () -> "00000000-0000-0000-0000-0000000000c0");
        registro.add("SALDO_MAXIMO_BILLETERA_BOB", () -> "1000000.00");
        registro.add("SALDO_MAXIMO_BILLETERA_USD", () -> "150000.00");
        registro.add("QR_INTERNO_CLAVE", () -> "clave-de-prueba-de-los-qr-internos-0001");
    }

    @BeforeEach
    void cuentas() {
        limpiar();
        String s = UUID.randomUUID().toString().substring(0, 6);
        porCobrar = "L.CXC.BOB." + s;
        ingreso = "L.ING.BOB." + s;
        fixtura.cuentaDeMovimiento(porCobrar, "ACTIVO", "DEUDORA", "BOB");
        fixtura.cuentaDeMovimiento(ingreso, "INGRESO", "ACREEDORA", "BOB");
    }

    @AfterEach
    void limpiar() {
        dsl.execute("DELETE FROM tarifas.corrida_de_atrasados");
        dsl.execute("DELETE FROM tarifas.evento_dominio WHERE tipo = ?", TIPO);
    }

    private UUID devengoViejo(UUID evento, int minuto) {
        UUID devengo = UUID.randomUUID();
        String carga =
                """
                {"moneda":"BOB","asiento":{"origenTipo":"COMISION","origenId":"%s","partidas":[
                  {"cuenta":"COMISIONES_POR_COBRAR","cuentaCodigo":"%s","debe":"10.00","haber":"0.00","moneda":"BOB"},
                  {"cuenta":"INGRESO_COMISIONES","cuentaCodigo":"%s","debe":"0.00","haber":"10.00","moneda":"BOB"}]}}
                """
                        .formatted(devengo, porCobrar, ingreso);
        dsl.execute(
                """
                INSERT INTO tarifas.evento_dominio (id, tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en,
                                                    estado, publicado_en)
                VALUES (?, ?, 'devengo', ?, ?::jsonb, gen_random_uuid(), ?::timestamptz, 'PUBLICADO', now())
                """,
                evento,
                TIPO,
                devengo,
                carga,
                desde.plusMinutes(minuto));
        return devengo;
    }

    private void reenviar(int cantidad) {
        dsl.transaction(t -> {
            t.dsl().execute("SET LOCAL ROLE svc_tarifas");
            var r = new ReenvioDeAtrasados("tarifas", t.dsl(), kafka, Set.of(TIPO), Duration.ofSeconds(30))
                    .publicar(
                            new ReenvioDeAtrasados.Pedido(Set.of(TIPO), desde, desde.plusDays(1)),
                            cantidad,
                            "operador.uno",
                            MOTIVO);
            assertThat(r.terminada()).isTrue();
        });
    }

    private static int cuenta(String sql, Object... valores) {
        return dsl.fetchOne(sql, valores).get(0, Integer.class);
    }

    private static int asientosDe(UUID devengo) {
        return cuenta("SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", devengo);
    }

    private static void esperarAsiento(UUID devengo) {
        Espera.hasta(
                Duration.ofSeconds(60),
                Duration.ofMillis(200),
                "el hecho atrasado no se asento",
                () -> asientosDe(devengo) >= 1);
    }

    @Test
    @DisplayName("el hecho atrasado se asienta una vez, y repetir la corrida o que ya estuviera asentado no suma otro")
    void seAsientaUnaVez() {
        UUID evento = UUID.randomUUID();
        UUID devengo = devengoViejo(evento, 1);
        reenviar(1);
        esperarAsiento(devengo);

        // Repetida con uno nuevo detras: cuando ese se asienta, el repetido ya paso por el oyente (misma particion).
        UUID testigo = devengoViejo(UUID.randomUUID(), 2);
        reenviar(2);
        esperarAsiento(testigo);

        assertThat(asientosDe(devengo)).isEqualTo(1);
        assertThat(asientosDe(testigo)).isEqualTo(1);
        assertThat(cuenta("SELECT count(*) FROM nucleo_financiero.evento_consumido WHERE id_evento = ?", evento))
                .isEqualTo(1);
        var suma = dsl.fetchOne(
                """
                SELECT sum(m.debe)::text, sum(m.haber)::text
                  FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                 WHERE a.origen_id = ?
                """,
                devengo);
        assertThat(suma.get(0)).isEqualTo("10.00").isEqualTo(suma.get(1));
        assertThat(dsl.fetchCount(DSL.table("tarifas.corrida_de_atrasados"))).isEqualTo(2);
    }
}
