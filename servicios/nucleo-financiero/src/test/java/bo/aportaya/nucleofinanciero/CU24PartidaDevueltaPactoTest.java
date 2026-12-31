package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarRecuperacionDelFondo;
import bo.aportaya.nucleofinanciero.consumo.ConsumidorDeAsientosKafka;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Modelo A · el mensaje de {@code garantia.partida_devuelta} tal como lo fija el pacto (garantia prueba que lo emite igual)
 * entra por el oyente real, con su tema y sus cabeceras. Contra PostgreSQL real; datos sinteticos.
 */
class CU24PartidaDevueltaPactoTest extends BaseDeEntregas {

    private static ConsumidorDeAsientosKafka oyente;

    @BeforeAll
    static void armarOyente() {
        var recuperaciones = new AsentarRecuperacionDelFondo(
                new Datos(dsl),
                soloAsiento,
                new CuentaBilleteraRepositorio(),
                new DestinoRepositorio(),
                new CuentasDeSistemaRepositorio(),
                libroReal,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                puente);
        oyente = new ConsumidorDeAsientosKafka(null, null, null, recuperaciones);
    }

    private static ConsumerRecord<String, String> mensaje(
            String caso, UUID evento, UUID grupo, UUID partida, UUID usuario) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        String carga = JSON.readTree(
                        Files.readString(raiz.resolve("contratos/pactos/garantia-nucleo-partida-devuelta.json")))
                .get(caso)
                .toString()
                .replace("\"GRUPO\"", "\"" + grupo + "\"")
                .replace("\"PARTIDA\"", "\"" + partida + "\"")
                .replace("\"USUARIO\"", "\"" + usuario + "\"");
        var registro = new ConsumerRecord<>("aportaya.garantia.partida_devuelta", 0, 0L, partida.toString(), carga);
        cabecera(registro, "event_id", evento.toString());
        cabecera(registro, "type", AsentarRecuperacionDelFondo.PARTIDA_DEVUELTA);
        cabecera(registro, "correlation_id", UUID.randomUUID().toString());
        return registro;
    }

    private static void cabecera(ConsumerRecord<String, String> registro, String nombre, String valor) {
        registro.headers().add(nombre, valor.getBytes(StandardCharsets.UTF_8));
    }

    private static void recibir(ConsumerRecord<String, String> registro) {
        conRolReal(() -> {
            oyente.alRecibir(registro);
            return null;
        });
    }

    private Aporte grupoConFondoYPozo() {
        var a = conPozo("450.00");
        alFondo(a, "80.00");
        return a;
    }

    private BigDecimal pozo(UUID grupo) {
        return saldoDelLibro(
                new DestinoRepositorio().cuentaDeGrupoEn(dsl, grupo, "BOB").orElseThrow());
    }

    private String clave(UUID partida) {
        return "partida-devuelta:" + partida;
    }

    private int movimientos(UUID partida) {
        return contar(
                "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?",
                clave(partida));
    }

    private void cuadrado(UUID partida) {
        assertThat(movimientos(partida)).isEqualTo(1);
        assertThat(asientosDe(partida)).isEqualTo(1);
        Asentado.exigir(
                dsl,
                dsl.fetchOne(
                                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?",
                                clave(partida))
                        .get(0, UUID.class));
    }

    @Test
    @DisplayName("cuadre: la de una reposicion sale de la billetera del fondo a la de quien pago, una sola vez")
    void reposicion() throws IOException {
        var a = grupoConFondoYPozo();
        UUID partida = UUID.randomUUID();
        BigDecimal pozoAntes = pozo(a.grupo());
        var registro = mensaje("reposicion", UUID.randomUUID(), a.grupo(), partida, a.usuario());

        recibir(registro);
        recibir(registro);

        assertThat(saldoDelFondo(a.grupo())).isEqualByComparingTo("50.00");
        assertThat(pozo(a.grupo())).isEqualByComparingTo(pozoAntes);
        cuadrado(partida);
    }

    @Test
    @DisplayName("cuadre: la de un sobrante sale del pozo del grupo y no toca el fondo, una sola vez")
    void sobrante() throws IOException {
        var a = grupoConFondoYPozo();
        UUID partida = UUID.randomUUID();
        BigDecimal pozoAntes = pozo(a.grupo());
        var registro = mensaje("sobrante", UUID.randomUUID(), a.grupo(), partida, a.usuario());

        recibir(registro);
        recibir(registro);

        assertThat(saldoDelFondo(a.grupo())).isEqualByComparingTo("80.00");
        assertThat(pozo(a.grupo())).isEqualByComparingTo(pozoAntes.subtract(new BigDecimal("30.00")));
        cuadrado(partida);
    }
}
