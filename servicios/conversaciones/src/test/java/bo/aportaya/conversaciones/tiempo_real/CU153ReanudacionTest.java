package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.AccesoAConversaciones;
import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.AutorizacionEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153ListarEventos;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.ConversacionNoVisible;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.EventoEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.FueraDelFeed;
import bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.FeedRepositorio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.UUID;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * CU-153 · reanudar por version contra PostgreSQL real, con L1 como DOBLE DECLARADO ({@link DoblesDeL1}). Datos
 * SINTETICOS. El corte del socket a mitad de la rafaga se prueba en {@code CU153SocketTest}; aca, el feed.
 */
class CU153ReanudacionTest extends BaseDeTiempoReal {

    private DoblesDeL1.Acceso acceso;
    private DoblesDeL1.Envio envio;
    private CU153ListarEventos feed;
    private UUID cliente;
    private UUID miembro;
    private UUID conversacion;

    static AutorizacionEnVivo autorizacion(AccesoAConversaciones acceso, MiembrosDelSocio miembros) {
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("acceso", acceso);
        fabrica.addBean("miembros", miembros);
        return new AutorizacionEnVivo(
                fabrica.getBeanProvider(AccesoAConversaciones.class), fabrica.getBeanProvider(MiembrosDelSocio.class));
    }

    @BeforeEach
    void preparar() {
        acceso = new DoblesDeL1.Acceso(dsl);
        envio = new DoblesDeL1.Envio(dsl, transaccion);
        feed = nuevoFeed(500);
        cliente = fixtura.usuario();
        miembro = fixtura.usuario();
        UUID socio = UUID.randomUUID();
        fixtura.miembro(socio, miembro, "ATENCION", true);
        conversacion = fixtura.conversacion(cliente, socio, miembro);
    }

    private CU153ListarEventos nuevoFeed(int maximo) {
        return new CU153ListarEventos(
                datos,
                new FeedRepositorio(),
                autorizacion(acceso, new DoblesDeL1.Miembros(dsl)),
                Reloj.delSistema(),
                maximo,
                30);
    }

    private void rafaga(int cuantos) {
        for (int i = 0; i < cuantos; i++) {
            envio.enviar(
                    i % 2 == 0 ? cliente : miembro,
                    conversacion,
                    new MensajeAEnviar(UUID.randomUUID(), "TEXTO", "hola " + i, null, null, null, null));
        }
    }

    private List<EventoEnVivo> listar(UUID quien, long desde, int limite) {
        return enTransaccion(() -> feed.listar(contextoDe(quien), conversacion, desde, limite))
                .eventos();
    }

    @Test
    @DisplayName(
            "Reintento: corte a mitad de una rafaga de 100 — la reanudacion entrega 100, 0 perdidos, 0 duplicados, en orden")
    void cortaYReanuda() {
        rafaga(100);
        var antesDelCorte = listar(cliente, 0, 50);
        long aplicado = antesDelCorte.get(antesDelCorte.size() - 1).version();
        var despues = listar(cliente, aplicado, 500);

        var todas = new java.util.ArrayList<Long>();
        antesDelCorte.forEach(e -> todas.add(e.version()));
        despues.forEach(e -> todas.add(e.version()));
        assertThat(todas)
                .containsExactlyElementsOf(
                        LongStream.rangeClosed(1, 100).boxed().toList());
    }

    @Test
    @DisplayName("Evento duplicado: version igual a la ultima → pagina vacia con ultimaVersion (nada que reanudar)")
    void alDia() {
        rafaga(3);
        var pagina = enTransaccion(() -> feed.listar(contextoDe(cliente), conversacion, 3, 200));
        assertThat(pagina.eventos()).isEmpty();
        assertThat(pagina.ultimaVersion()).isEqualTo(3);
    }

    @Test
    @DisplayName("Rechaza: version fuera del feed (faltan mas que el tope) → AP-CU153-02")
    void faltanDemasiados() {
        feed = nuevoFeed(5);
        rafaga(7);
        assertThatThrownBy(() -> listar(cliente, 0, 5)).isInstanceOf(FueraDelFeed.class);
        assertThat(listar(cliente, 2, 5)).hasSize(5);
    }

    @Test
    @DisplayName("Rechaza: el primer evento que falta es mas viejo que la ventana de 30 dias → AP-CU153-02")
    void fueraDeLaVentana() {
        fixtura.eventoViejo(conversacion, "ENTREGADO", "{\"lado\":\"SOCIO\",\"hastaSecuencia\":0}", 31);
        rafaga(1);
        assertThatThrownBy(() -> listar(cliente, 0, 10)).isInstanceOf(FueraDelFeed.class);
        assertThat(listar(cliente, 1, 10)).extracting(EventoEnVivo::version).containsExactly(2L);
    }

    @Test
    @DisplayName("Rechaza: conversacion ajena o inexistente → 404 igual (BOLA)")
    void ajena() {
        rafaga(1);
        UUID otro = fixtura.usuario();
        assertThatThrownBy(() -> listar(otro, 0, 10)).isInstanceOf(ConversacionNoVisible.class);
        assertThatThrownBy(() -> enTransaccion(() -> feed.listar(contextoDe(cliente), UUID.randomUUID(), 0, 10)))
                .isInstanceOf(ConversacionNoVisible.class);
    }

    @Test
    @DisplayName("Rechaza: miembro pasado a VENTAS ya no lee el feed; el acceso caido falla cerrado")
    void sinAccesoVigente() {
        rafaga(1);
        assertThat(listar(miembro, 0, 10)).hasSize(1);
        fixtura.miembro(socioDe(conversacion), miembro, "VENTAS", true);
        assertThatThrownBy(() -> listar(miembro, 0, 10)).isInstanceOf(ConversacionNoVisible.class);

        acceso.caido.set(true);
        assertThatThrownBy(() -> listar(cliente, 0, 10)).isInstanceOf(ConversacionNoVisible.class);
    }

    @Test
    @DisplayName("Rechaza: idCliente para quien no es el autor — el mensaje del evento depende de quien mira")
    void vistaPorEspectador() {
        rafaga(1);
        var delCliente = listar(cliente, 0, 1).get(0).mensaje();
        var delSocio = listar(miembro, 0, 1).get(0).mensaje();

        assertThat(delCliente)
                .containsEntry("esMio", true)
                .containsKey("idCliente")
                .containsEntry("texto", "hola 0");
        assertThat(delSocio).containsEntry("esMio", false).doesNotContainKey("idCliente");
    }

    @Test
    @DisplayName("Rechaza: carpetaId hacia el lado del cliente — viaja solo hacia el lado del socio")
    void carpetaSoloAlSocio() {
        fixtura.eventoViejo(
                conversacion,
                "CONVERSACION_ACTUALIZADA",
                "{\"bloqueadaPorCliente\":false,\"bloqueadaPorSocio\":false,\"carpetaId\":\"" + UUID.randomUUID()
                        + "\"}",
                0);
        assertThat(listar(cliente, 0, 1).get(0).datos()).doesNotContainKey("carpetaId");
        assertThat(listar(miembro, 0, 1).get(0).datos()).containsKey("carpetaId");
    }

    private UUID socioDe(UUID conv) {
        return dslFixtura
                .fetchOne("SELECT socio_comercial_id FROM conversaciones.conversacion WHERE id = ?", conv)
                .get(0, UUID.class);
    }

    @Test
    @DisplayName("Rechaza: una segunda fila del feed con la misma version (R-CHT-03, version unica y append-only)")
    void versionUnicaEnElFeed() {
        rafaga(1);
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO conversaciones.evento_conversacion
                            (id, conversacion_id, version, tipo, datos, ocurrido_en)
                        VALUES (gen_random_uuid(), ?, 1, 'CONVERSACION_ACTUALIZADA', '{}'::jsonb, now())
                        """,
                        conversacion))
                .hasMessageContaining("uq_evento_conversacion_conversacion_id_version");
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.evento_conversacion WHERE conversacion_id = ?",
                        conversacion))
                .isEqualTo(1);
    }
}
