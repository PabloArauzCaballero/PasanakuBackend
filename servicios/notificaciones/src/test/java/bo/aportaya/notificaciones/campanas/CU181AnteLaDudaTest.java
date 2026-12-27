package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush.Entrega;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-181 · ante la duda, un aviso de menos: vencimiento, tope y permiso (revision R5 de #999). */
class CU181AnteLaDudaTest extends BaseDeCampanas {

    private UUID sale() {
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        envio.enviarLote(10);
        return c.id();
    }

    @Test
    @DisplayName(
            "Dado un aviso comercial que sale · Cuando el teléfono está apagado · Entonces el aviso vence al empezar el próximo descanso")
    void vencimiento() {
        alcanzable();
        reloj.adelantar(Duration.ofHours(7).plusMinutes(55)); // 19:55 en La Paz
        sale();
        assertThat(proveedor.avisos.get(0).vence()).contains(Instant.parse("2026-12-26T00:00:00Z"));
    }

    @Test
    @DisplayName(
            "Dado un proveedor que entrega y no contesta · Cuando salen más campañas · Entonces la persona no recibe más que el máximo del período")
    void topeSinRespuesta() {
        alcanzable();
        proveedor.responder = t -> Entrega.sinRespuesta();
        UUID primera = sale();
        for (int i = 0; i < 5; i++) {
            sale();
            reloj.adelantar(Duration.ofMinutes(5));
        }
        proveedor.responder = t -> Entrega.entregado("ok");
        for (int i = 0; i < 3; i++) {
            sale();
        }
        assertThat(proveedor.telefonos).hasSize(2);
        assertThat(motivoDe(primera)).isEqualTo("SIN_CONFIRMAR");
        assertThat(medida(primera, "SIN_CONFIRMAR")).contains(1);
        assertThat(medida(primera, "FALLIDOS")).contains(0);
        assertThat(medida(primera, "ACEPTADOS")).contains(0);
    }

    @Test
    @DisplayName("reintento: un error del proveedor se reintenta y ocupa el cupo; un rechazo seguro lo libera")
    void quienLiberaElCupo() {
        politica(1);
        alcanzable();
        proveedor.responder = t -> Entrega.noDisponible();
        sale();
        proveedor.responder = t -> Entrega.conError();
        sale();
        assertThat(proveedor.telefonos).as("el rechazo seguro no ocupo el cupo").hasSize(2);
        proveedor.responder = t -> Entrega.entregado("ok");
        sale();
        assertThat(proveedor.telefonos).as("el error si").hasSize(2);
    }

    @Test
    @DisplayName(
            "Dado un proceso que se cae después de pasarle el aviso al proveedor · Cuando otro lo retoma · Entonces no lo repite y queda sin confirmar")
    void caidaEnCamino() {
        alcanzable();
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        proveedor.responder = t -> {
            throw new IllegalStateException("se corto la luz");
        };
        envio.enviarLote(10);
        proveedor.responder = t -> Entrega.entregado("ok");
        reloj.adelantar(Duration.ofMinutes(7));
        envio.enviarLote(10);

        assertThat(proveedor.telefonos).hasSize(1);
        assertThat(motivoDe(c.id())).isEqualTo("SIN_CONFIRMAR");
        assertThat(gestion.ver(c.id(), autora).estado()).isEqualTo("ENVIADA");
    }

    @Test
    @DisplayName("compensacion: una campana cancelada con el envio a medias no deja a la persona afuera para siempre")
    void huerfana() {
        politica(1);
        alcanzable();
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        proveedor.responder = t -> {
            throw new IllegalStateException("se corto la luz");
        };
        envio.enviarLote(10);
        gestion.cancelar(c.id(), autora);
        assertThat(cuantos(c.id(), "RECLAMADO")).isEqualTo(1);

        proveedor.responder = t -> Entrega.entregado("ok");
        reloj.adelantar(Duration.ofDays(8));
        sale();
        assertThat(proveedor.telefonos).hasSize(2);
    }

    @Test
    @DisplayName(
            "Dado un retiro que todavía no llegó · Cuando sale una campaña · Entonces se le pregunta a identidad y esa persona no la recibe")
    void retiroDemorado() {
        UUID p = alcanzable();
        alcanzable();
        dueno.retiraron.add(p);
        var c = sale();

        assertThat(proveedor.telefonos).hasSize(1).doesNotContain("tel-campana-" + p);
        assertThat(cuantos(c, "OMITIDO")).isEqualTo(1);
        assertThat(dueno.consultas.get())
                .as("una consulta por lote, no por persona")
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado que identidad no contesta o contesta algo que no se entiende · Cuando hay una campaña por salir · Entonces no sale nada y sigue sola cuando vuelve")
    void identidadCaida() {
        alcanzable();
        aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        for (var caida : List.of(
                new DuenoNoDisponible("identidad", "red"), new RespuestaFueraDeContrato("identidad", "vacio"))) {
            dueno.caida = caida;
            assertThat(envio.enviarLote(10)).isZero();
            assertThat(proveedor.telefonos).isEmpty();
            reloj.adelantar(Duration.ofMinutes(2));
        }
        dueno.caida = null;
        envio.enviarLote(10);
        assertThat(proveedor.telefonos).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dado un lote que tarda más de un minuto · Cuando sigue · Entonces vuelve a preguntar quiénes lo permiten")
    void consultaVieja() {
        for (int i = 0; i < 3; i++) {
            alcanzable();
        }
        proveedor.responder = t -> {
            // Cada envio tarda 40 segundos: al tercero la respuesta ya tiene 80.
            reloj.adelantar(Duration.ofSeconds(40));
            fixtura.fetch("SELECT usuario_id FROM notificaciones.permiso_marketing")
                    .forEach(f -> dueno.retiraron.add(f.get(0, UUID.class)));
            return Entrega.entregado("ok");
        };
        UUID c = sale();
        assertThat(dueno.consultas.get()).isEqualTo(2);
        assertThat(proveedor.telefonos).hasSize(2);
        assertThat(cuantos(c, "OMITIDO")).isEqualTo(1);
    }
}
