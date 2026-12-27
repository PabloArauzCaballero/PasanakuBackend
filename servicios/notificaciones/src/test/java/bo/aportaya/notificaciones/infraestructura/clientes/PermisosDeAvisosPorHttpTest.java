package bo.aportaya.notificaciones.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.PermisosDeAvisosComerciales;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-181 · la consulta del permiso contra un doble que sirve el ejemplo del pacto. El productor lo prueba en identidad. */
class PermisosDeAvisosPorHttpTest {

    private static final String PACTO = "identidad-notificaciones-permisos-de-avisos-consulta.json";
    private static final UUID NO = UUID.fromString("e0000000-0000-4000-8000-000000000031");
    private static final UUID SI = UUID.fromString("e0000000-0000-4000-8000-000000000032");

    private DuenoDeEnsayo dueno;
    private PermisosDeAvisosComerciales permisos;

    @BeforeEach
    void levantar() throws Exception {
        dueno = new DuenoDeEnsayo();
        permisos = new PermisosDeAvisosPorHttp(Pactos.cliente(dueno, "identidad"));
    }

    @AfterEach
    void bajar() {
        dueno.close();
    }

    @Test
    @DisplayName("correcto: el ejemplo del pacto deja solo a quien lo permite, y pregunta por todos en una llamada")
    void correcto() {
        dueno.responde(200, Pactos.texto(Pactos.ejemplo(PACTO, "algunas-lo-permiten")));
        assertThat(permisos.vigentes(Set.of(NO, SI), UUID.randomUUID())).containsExactly(SI);
        assertThat(dueno.recibidos).hasSize(1);
        assertThat(dueno.recibidos.get(0).rutaYConsulta())
                .startsWith("/identidad/permiso-de-avisos/vigentes?usuarios=")
                .contains(NO.toString())
                .contains(SI.toString());
    }

    @Test
    @DisplayName("limite: nadie lo permite es una respuesta valida; sin personas no sale la llamada")
    void limite() {
        dueno.responde(200, "{\"vigentes\":[]}");
        assertThat(permisos.vigentes(Set.of(NO), UUID.randomUUID())).isEmpty();
        assertThat(permisos.vigentes(Set.of(), UUID.randomUUID())).isEmpty();
        assertThat(dueno.recibidos).hasSize(1);
    }

    @Test
    @DisplayName("rechaza: sin la lista, con personas que no se preguntaron, un 404, un 403 o un 500 nunca son un si")
    void invalido() {
        for (String malo : new String[] {"{}", "{\"vigentes\":null}", "{\"vigentes\":[\"" + SI + "\"]}"}) {
            dueno.responde(200, malo);
            assertThatThrownBy(() -> permisos.vigentes(Set.of(NO), UUID.randomUUID()))
                    .as(malo)
                    .isInstanceOf(RespuestaFueraDeContrato.class);
        }
        dueno.responde(404, "");
        assertThatThrownBy(() -> permisos.vigentes(Set.of(NO), UUID.randomUUID()))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        for (int estado : new int[] {403, 500}) {
            dueno.responde(estado, "");
            assertThatThrownBy(() -> permisos.vigentes(Set.of(NO), UUID.randomUUID()))
                    .as("HTTP " + estado)
                    .isInstanceOf(DuenoNoDisponible.class);
        }
    }
}
