package bo.aportaya.notificaciones.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H12.S1.M1 · {@link ClienteDelDueno} contra un dueño DE ENSAYO ({@link DuenoDeEnsayo}, HTTP real del JDK), en los tres
 * niveles de la regla 65: correcto (200 con credencial de servicio y traza), límite (404 = no existe; 5xx que se
 * recupera al reintentar) e inválido (sin credencial, 5xx persistente, tiempo máximo, 403, 400, cuerpo ilegible,
 * circuito abierto).
 */
class ClienteDelDuenoTest {

    private static final String CREDENCIAL_DE_PRUEBA = "credencial-sintetica-notificaciones";
    private static final UUID CORRELACION = UUID.fromString("c0000000-0000-4000-8000-0000000000aa");

    private record Cuerpo(String valor) {}

    private DuenoDeEnsayo dueno;

    @BeforeEach
    void levantar() throws Exception {
        dueno = new DuenoDeEnsayo();
    }

    @AfterEach
    void bajar() {
        dueno.close();
    }

    private ClienteDelDueno cliente(CredencialDeServicio credencial, ResilienciaDeConsultas resiliencia) {
        return new ClienteDelDueno(DuenoDeEnsayo.constructor(), dueno.url(), "grupos", credencial, resiliencia);
    }

    private ClienteDelDueno cliente() {
        return cliente(
                CredencialDeServicio.fija(CREDENCIAL_DE_PRUEBA),
                new ResilienciaDeConsultas(
                        Duration.ofMillis(500), 3, Duration.ofMillis(10), 10, 50, Duration.ofSeconds(30)));
    }

    @Test
    @DisplayName(
            "correcto: Dado un dueño que contesta 200 · Cuando se consulta · Entonces vuelve el cuerpo y el pedido fue un GET con la credencial de SERVICIO y la traza del evento")
    void correcto() {
        dueno.responde(200, "{\"valor\":\"ok\"}");

        var cuerpo = cliente().consultar("/grupos/{id}/destinatarios-de-avisos", Cuerpo.class, CORRELACION, "g1");

        assertThat(cuerpo).contains(new Cuerpo("ok"));
        assertThat(dueno.recibidos).hasSize(1);
        var pedido = dueno.recibidos.get(0);
        assertThat(pedido.metodo()).isEqualTo("GET");
        assertThat(pedido.rutaYConsulta()).isEqualTo("/grupos/g1/destinatarios-de-avisos");
        assertThat(pedido.autorizacion()).isEqualTo("Bearer " + CREDENCIAL_DE_PRUEBA);
        assertThat(pedido.traza()).isEqualTo(CORRELACION.toString());
    }

    @Test
    @DisplayName("limite: Dado un dueño que responde 404 · Cuando se consulta · Entonces es vacio y no se reintenta")
    void noExiste() {
        dueno.responde(404, "");

        assertThat(cliente().consultar("/x", Cuerpo.class, CORRELACION)).isEmpty();
        assertThat(dueno.recibidos).hasSize(1);
    }

    @Test
    @DisplayName(
            "limite: Dado un dueño que da 503 dos veces y despues 200 · Cuando se consulta · Entonces el GET se reintenta y vuelve el cuerpo (3 pedidos)")
    void seRecuperaAlReintentar() {
        dueno.responde(503, "").responde(503, "").responde(200, "{\"valor\":\"tarde\"}");

        assertThat(cliente().consultar("/x", Cuerpo.class, CORRELACION)).contains(new Cuerpo("tarde"));
        assertThat(dueno.recibidos).hasSize(3);
    }

    @Test
    @DisplayName(
            "rechaza sin credencial de servicio: no sale ningun pedido y la falla es reintentable (DuenoNoDisponible)")
    void sinCredencial() {
        var sin = cliente(CredencialDeServicio.ninguna(), ResilienciaDeConsultas.porOmision());

        assertThatThrownBy(() -> sin.consultar("/x", Cuerpo.class, CORRELACION))
                .isInstanceOf(DuenoNoDisponible.class)
                .isNotInstanceOf(IllegalArgumentException.class);
        assertThat(dueno.recibidos).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza 500 persistente: se agotan los 3 intentos y la falla es DuenoNoDisponible (reintentable, no cola muerta directa)")
    void cincoCientosPersistente() {
        dueno.responde(500, "{\"detalle\":\"no se loguea\"}");

        assertThatThrownBy(() -> cliente().consultar("/x", Cuerpo.class, CORRELACION))
                .isInstanceOf(DuenoNoDisponible.class)
                .hasMessageContaining("500")
                .hasMessageNotContaining("no se loguea");
        assertThat(dueno.recibidos).hasSize(3);
    }

    @Test
    @DisplayName("rechaza tiempo maximo: un dueño que tarda mas que el tiempo maximo es DuenoNoDisponible")
    void tiempoMaximo() {
        dueno.tarda(1_500, "{\"valor\":\"tarde\"}");
        var corto = cliente(
                CredencialDeServicio.fija(CREDENCIAL_DE_PRUEBA),
                new ResilienciaDeConsultas(
                        Duration.ofMillis(200), 1, Duration.ofMillis(10), 10, 50, Duration.ofSeconds(30)));

        assertThatThrownBy(() -> corto.consultar("/x", Cuerpo.class, CORRELACION))
                .isInstanceOf(DuenoNoDisponible.class)
                .hasMessageContaining("tiempo maximo");
    }

    @Test
    @DisplayName(
            "rechaza 403 (credencial sin el permiso): reintentable y sin reintento HTTP; 400: fuera de contrato (cola muerta)")
    void cuatroCientos() {
        dueno.responde(403, "");
        assertThatThrownBy(() -> cliente().consultar("/x", Cuerpo.class, CORRELACION))
                .isInstanceOf(DuenoNoDisponible.class);
        assertThat(dueno.recibidos).hasSize(1);

        dueno.responde(400, "");
        assertThatThrownBy(() -> cliente().consultar("/x", Cuerpo.class, CORRELACION))
                .isInstanceOf(RespuestaFueraDeContrato.class)
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("rechaza cuerpo ilegible o vacio: fuera de contrato, sin reintentar")
    void ilegible() {
        dueno.responde(200, "no es json");
        assertThatThrownBy(() -> cliente().consultar("/x", Cuerpo.class, CORRELACION))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        assertThat(dueno.recibidos).hasSize(1);
    }

    @Test
    @DisplayName(
            "rechaza con circuito abierto: tras una ventana de fallos no sale la llamada y la falla es DuenoNoDisponible")
    void circuitoAbierto() {
        dueno.responde(500, "");
        var conVentanaChica = cliente(
                CredencialDeServicio.fija(CREDENCIAL_DE_PRUEBA),
                new ResilienciaDeConsultas(
                        Duration.ofMillis(500), 1, Duration.ofMillis(10), 2, 50, Duration.ofSeconds(60)));
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> conVentanaChica.consultar("/x", Cuerpo.class, CORRELACION))
                    .isInstanceOf(DuenoNoDisponible.class);
        }
        int antes = dueno.recibidos.size();

        assertThatThrownBy(() -> conVentanaChica.consultar("/x", Cuerpo.class, CORRELACION))
                .isInstanceOf(DuenoNoDisponible.class)
                .hasMessageContaining("circuito abierto");
        assertThat(conVentanaChica.estado().name()).isEqualTo("OPEN");
        assertThat(dueno.recibidos).hasSize(antes);
    }
}
