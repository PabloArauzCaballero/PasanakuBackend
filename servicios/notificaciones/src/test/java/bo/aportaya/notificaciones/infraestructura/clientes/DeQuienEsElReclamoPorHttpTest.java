package bo.aportaya.notificaciones.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.DeQuienEsElReclamo;
import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-52 · lado consumidor de la lectura «a quien avisar», contra un doble que sirve el ejemplo del pacto. */
class DeQuienEsElReclamoPorHttpTest {

    private static final String PACTO = "cumplimiento-notificaciones-destinatario-de-reclamo.json";
    private static final UUID AGREGADO = UUID.randomUUID();

    private DuenoDeEnsayo ensayo;
    private DeQuienEsElReclamo dueno;

    @BeforeEach
    void levantar() throws Exception {
        ensayo = new DuenoDeEnsayo();
        dueno = new DeQuienEsElReclamoPorHttp(Pactos.cliente(ensayo, "cumplimiento"));
    }

    @AfterEach
    void bajar() {
        ensayo.close();
    }

    @Test
    @DisplayName("correcto: lee la persona y el codigo, diciendo si pregunta por un reclamo o una instancia")
    void correcto() {
        ensayo.responde(200, Pactos.texto(Pactos.ejemplo(PACTO, "del-reclamo")));

        var quien = dueno.de(AGREGADO, false, UUID.randomUUID());
        dueno.de(AGREGADO, true, UUID.randomUUID());

        assertThat(quien.codigo()).isEqualTo("REC-2026-0001");
        assertThat(ensayo.recibidos.get(0).rutaYConsulta())
                .isEqualTo("/reclamos/para-avisar/" + AGREGADO + "?tipo=RECLAMO");
        assertThat(ensayo.recibidos.get(1).rutaYConsulta()).endsWith("?tipo=INSTANCIA");
    }

    @Test
    @DisplayName("rechaza: sin persona, sin codigo o 404 no hay a quien avisar; 403 y 500 se reintentan")
    void invalido() {
        for (String malo : new String[] {"{}", "{\"codigo\":\"REC\"}", "{\"usuarioId\":\"" + AGREGADO + "\"}"}) {
            ensayo.responde(200, malo);
            assertThatThrownBy(() -> dueno.de(AGREGADO, false, UUID.randomUUID()))
                    .as(malo)
                    .isInstanceOf(RespuestaFueraDeContrato.class);
        }
        ensayo.responde(404, "");
        assertThatThrownBy(() -> dueno.de(AGREGADO, false, UUID.randomUUID()))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        for (int estado : new int[] {403, 500}) {
            ensayo.responde(estado, "");
            assertThatThrownBy(() -> dueno.de(AGREGADO, false, UUID.randomUUID()))
                    .as("HTTP " + estado)
                    .isInstanceOf(DuenoNoDisponible.class);
        }
    }
}
