package bo.aportaya.notificaciones.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.PersonasALasQueLesRige;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · lado consumidor del pacto de titulares activos, contra un doble que sirve sus ejemplos. */
class PersonasALasQueLesRigePorHttpTest {

    private static final String PACTO = "nucleo-financiero-notificaciones-titulares-activos.json";
    private static final UUID TARIFARIO = UUID.randomUUID();

    private DuenoDeEnsayo dueno;
    private PersonasALasQueLesRige personas;

    @BeforeEach
    void levantar() throws Exception {
        dueno = new DuenoDeEnsayo();
        personas = new PersonasALasQueLesRigePorHttp(Pactos.cliente(dueno, "nucleo-financiero"));
    }

    @AfterEach
    void bajar() {
        dueno.close();
    }

    private PersonasALasQueLesRige.Pagina pagina(String desde) {
        return personas.pagina(TARIFARIO, desde, 200, UUID.randomUUID());
    }

    @Test
    @DisplayName("correcto: lee la pagina y pide la siguiente con su marca")
    void correcto() {
        dueno.responde(200, Pactos.texto(Pactos.ejemplo(PACTO, "con-mas")));
        var primera = pagina(null);
        assertThat(primera.personas()).hasSize(2);
        assertThat(primera.siguiente()).isEqualTo("e3400000-0000-4000-8000-000000000002");

        dueno.responde(200, Pactos.texto(Pactos.ejemplo(PACTO, "ultima")));
        assertThat(pagina(primera.siguiente()).siguiente()).isNull();

        assertThat(dueno.recibidos.get(0).rutaYConsulta()).isEqualTo("/billetera/titulares-activos?limite=200");
        assertThat(dueno.recibidos.get(1).rutaYConsulta())
                .isEqualTo("/billetera/titulares-activos?limite=200&despuesDe=" + primera.siguiente());
    }

    @Test
    @DisplayName("limite: nadie es una respuesta valida")
    void limite() {
        dueno.responde(200, "{\"titulares\":[]}");
        assertThat(pagina(null).personas()).isEmpty();
    }

    @Test
    @DisplayName("rechaza: un 404, un 403, un 500 o una pagina mal armada nunca son «no hay a quien avisar»")
    void invalido() {
        String marca = "e3400000-0000-4000-8000-000000000002";
        for (String malo : new String[] {
            "{}",
            "{\"titulares\":[null]}",
            "{\"titulares\":[],\"siguiente\":\"" + marca + "\"}",
            "{\"titulares\":[\"no-es-uuid\"]}",
        }) {
            dueno.responde(200, malo);
            assertThatThrownBy(() -> pagina(null)).as(malo).isInstanceOf(RespuestaFueraDeContrato.class);
        }
        dueno.responde(404, "");
        assertThatThrownBy(() -> pagina(null)).isInstanceOf(RespuestaFueraDeContrato.class);
        for (int estado : new int[] {403, 500}) {
            dueno.responde(estado, "");
            assertThatThrownBy(() -> pagina(null)).as("HTTP " + estado).isInstanceOf(DuenoNoDisponible.class);
        }
    }
}
