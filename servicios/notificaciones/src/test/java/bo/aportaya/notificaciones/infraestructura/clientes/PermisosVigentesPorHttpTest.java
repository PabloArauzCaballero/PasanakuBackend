package bo.aportaya.notificaciones.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.PermisosVigentes;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-98 · la consulta del permiso contra un doble que sirve el ejemplo del pacto. El productor lo prueba en identidad. */
class PermisosVigentesPorHttpTest {

    private static final String PACTO = "identidad-notificaciones-permiso-vigente-consulta.json";
    private static final UUID QUIEN = UUID.fromString("e0000000-0000-4000-8000-000000000031");
    private static final List<String> PIDE = List.of("TABLERO_RIESGOS_VER", "AUDITOR_INTERNO");

    private DuenoDeEnsayo dueno;
    private PermisosVigentes permisos;

    @BeforeEach
    void levantar() throws Exception {
        dueno = new DuenoDeEnsayo();
        permisos = new PermisosVigentesPorHttp(Pactos.cliente(dueno, "identidad"));
    }

    @AfterEach
    void bajar() {
        dueno.close();
    }

    @Test
    @DisplayName("correcto: el ejemplo del pacto dice que si, preguntando por la persona y los permisos")
    void correcto() {
        dueno.responde(200, Pactos.texto(Pactos.ejemplo(PACTO, "lo-tiene")));
        assertThat(permisos.tieneAlguno(QUIEN, PIDE, UUID.randomUUID())).isTrue();
        assertThat(dueno.recibidos.get(0).rutaYConsulta())
                .startsWith("/identidad/permisos-vigentes/comprobacion?usuario=" + QUIEN)
                .contains("TABLERO_RIESGOS_VER")
                .contains("AUDITOR_INTERNO");
    }

    @Test
    @DisplayName("limite: que no es una respuesta valida; sin permisos que pedir no sale la llamada")
    void limite() {
        dueno.responde(200, "{\"vigente\":false}");
        assertThat(permisos.tieneAlguno(QUIEN, PIDE, UUID.randomUUID())).isFalse();
        assertThat(permisos.tieneAlguno(QUIEN, List.of(), UUID.randomUUID())).isFalse();
        assertThat(dueno.recibidos).hasSize(1);
    }

    @Test
    @DisplayName("rechaza: sin el campo, un 404, un 403 o un 500 nunca son un si")
    void invalido() {
        for (String malo : new String[] {"{}", "{\"vigente\":null}"}) {
            dueno.responde(200, malo);
            assertThatThrownBy(() -> permisos.tieneAlguno(QUIEN, PIDE, UUID.randomUUID()))
                    .as(malo)
                    .isInstanceOf(RespuestaFueraDeContrato.class);
        }
        dueno.responde(404, "");
        assertThatThrownBy(() -> permisos.tieneAlguno(QUIEN, PIDE, UUID.randomUUID()))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        for (int estado : new int[] {403, 500}) {
            dueno.responde(estado, "");
            assertThatThrownBy(() -> permisos.tieneAlguno(QUIEN, PIDE, UUID.randomUUID()))
                    .as("HTTP " + estado)
                    .isInstanceOf(DuenoNoDisponible.class);
        }
    }
}
