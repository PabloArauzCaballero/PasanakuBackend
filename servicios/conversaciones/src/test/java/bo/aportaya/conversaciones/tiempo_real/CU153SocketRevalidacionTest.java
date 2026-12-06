package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.web.tiempo_real.SocketsEnVivo;
import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import bo.aportaya.plataforma.web.seguridad.RevocacionDeSesion;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-153 · lo que cambia DESPUES de conectar (R0 de #642, hallazgos 5, 6, 7 y 8): la sesion revocada con el socket
 * abierto, el miembro pasado a VENTAS mientras alguien escribe, la caida breve del puerto de acceso y el marco binario.
 * L1 es DOBLE DECLARADO ({@link DoblesDeL1}). Datos SINTETICOS.
 */
class CU153SocketRevalidacionTest extends BaseDeSocket {

    @Test
    @DisplayName("Rechaza: la sesion revocada despues de conectar cierra con 4401 al enviar y no guarda nada")
    void revocadaAntesDeEnviar() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            servidor.bean(ListaDeRevocaciones.class)
                    .registrar(new RevocacionDeSesion(
                            sesionDelCliente,
                            cliente,
                            Instant.now(),
                            Instant.now().plusSeconds(3600)));
            c.mandar(enviar(conversacion, UUID.randomUUID(), "hola"));
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4401);
        }
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", conversacion))
                .isZero();
    }

    @Test
    @DisplayName("Rechaza: un miembro pasado a VENTAS no recibe escribiendo de la conversacion que seguia")
    void escribiendoNoLlegaAVentas() throws Exception {
        try (var delSocio = conectado(miembro, UUID.randomUUID(), List.of(reanudar(conversacion, 0)));
                var delCliente = conectado(cliente, sesionDelCliente, List.of(reanudar(conversacion, 0)))) {
            fixtura.miembro(socio, miembro, "VENTAS", true);
            delCliente.mandar(Map.of("tipo", "escribiendo", "conversacionId", conversacion.toString()));
            assertThat(delSocio.marcosEn("escribiendo", Duration.ofSeconds(1))).isZero();
        }
    }

    @Test
    @DisplayName(
            "Reintento: una caida breve del puerto de acceso no cierra con 4403 y al volver la reanudacion completa")
    void caidaBreveNoCierra4403() throws Exception {
        var envio = servidor.bean(DoblesDeL1.Envio.class);
        var acceso = servidor.bean(DoblesDeL1.Acceso.class);
        var sockets = servidor.bean(SocketsEnVivo.class);
        try (var c = conectado(cliente, sesionDelCliente, List.of(reanudar(conversacion, 0)))) {
            acceso.caido.set(true);
            long v1 = envio.enviar(miembro, conversacion, mensaje(1)).version();
            sockets.alPublicarse(conversacion, v1, cliente, socio);
            assertThat(c.eventosEn(Duration.ofMillis(500))).isZero();
            assertThat(c.cierre).isNotDone();
            acceso.caido.set(false);
            long v2 = envio.enviar(miembro, conversacion, mensaje(2)).version();
            sockets.alPublicarse(conversacion, v2, cliente, socio);
            c.esperarVersion(conversacion, v2, ESPERA);
            assertThat(c.aplicados).containsExactly(v1, v2);
            assertThat(c.huecos).isZero();
            assertThat(c.cierre).isNotDone();
        }
    }

    @Test
    @DisplayName("Rechaza: un marco binario responde AP-RT-01 sin cerrar y cuenta como invalido")
    void marcoBinario() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandarBinario(new byte[] {1, 2, 3});
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-01");
            assertThat(c.cierre).isNotDone();
            c.mandarBinario(new byte[] {4});
            c.mandarBinario(new byte[] {5});
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(1008);
        }
    }
}
