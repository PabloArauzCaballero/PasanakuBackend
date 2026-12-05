package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-151 contra PostgreSQL real; publicidad es el doble declarado {@link SociosDeEnsayo}. */
class CU151IniciarConversacionTest extends BaseDelChat {

    @Test
    @DisplayName("Dado un participante con sesión y un socio ACTIVO · Cuando inicia una conversación con el socio dos"
            + " veces · Entonces recibe la misma conversación y existe una sola")
    void dosVecesLaMisma() {
        UUID cliente = usuario();
        UUID socio = socios.socio("Panaderia Sintetica", "https://cdn.ejemplo.invalid/logo.png");

        var primera = cu151.iniciar(socio, null, como(cliente));
        var segunda = cu151.iniciar(socio, null, como(cliente));

        assertThat(primera.creada()).isTrue();
        assertThat(segunda.creada()).isFalse();
        assertThat(segunda.conversacionId()).isEqualTo(primera.conversacionId());
        assertThat(primera.miLado()).isEqualTo(Lado.CLIENTE);
        assertThat(primera.nombreSocio()).isEqualTo("Panaderia Sintetica");
        assertThat(primera.logoSocioUrl()).isEqualTo("https://cdn.ejemplo.invalid/logo.png");
        assertThat(primera.nombreCliente()).isEqualTo("Cliente");
        assertThat(primera.carpetaId()).isNull();
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.conversacion WHERE cliente_id = ? AND socio_comercial_id = ?",
                        cliente,
                        socio))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.evento_dominio WHERE tipo = 'conversaciones.conversacion_iniciada'
                        AND agregado_id = ?""",
                        primera.conversacionId()))
                .as("el outbox se escribe una sola vez, con la creacion")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un participante que inicia desde un producto de otro socio · Cuando pide iniciar la conversación"
            + " · Entonces recibe 422 AP-CU151-02 y no se crea nada")
    void productoDeOtroSocio() {
        UUID cliente = usuario();
        UUID socio = socios.socio("Socio A", null);
        UUID otro = socios.socio("Socio B", null);
        UUID producto = socios.producto(otro);

        assertThatThrownBy(() -> cu151.iniciar(socio, producto, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU151-02"));
        assertThat(contar("SELECT count(*) FROM conversaciones.conversacion WHERE cliente_id = ?", cliente))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado que publicidad no responde · Cuando un participante inicia una conversación · Entonces recibe 503"
                    + " AP-CU151-03 y no se crea nada")
    void publicidadCaida() {
        UUID cliente = usuario();
        UUID socio = socios.socio("Socio caido", null);
        socios.caer();

        assertThatThrownBy(() -> cu151.iniciar(socio, null, como(cliente)))
                .isInstanceOf(ErroresDelChat.NoDisponible.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU151-03"));
        assertThat(contar("SELECT count(*) FROM conversaciones.conversacion WHERE cliente_id = ?", cliente))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.participante_conversacion WHERE usuario_id = ?", cliente))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un participante que no es parte de una conversación · Cuando pide ver esa conversación · Entonces"
                    + " recibe 404")
    void ajenaEs404() {
        UUID conversacion = conversacion(usuario(), usuario());
        UUID extrano = usuario();

        assertThatThrownBy(() -> cu151.ver(conversacion, como(extrano)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu151.ver(UUID.randomUUID(), como(extrano)))
                .as("la que no existe responde igual: no se cuenta por que")
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }

    @Test
    @DisplayName("rechaza que un miembro del socio le escriba a su propio socio (AP-CU151-01)")
    void miembroNoSeEscribe() {
        UUID socio = socios.socio("Socio propio", null);
        UUID admin = usuario();
        miembro(socio, admin, RolDeSocio.ADMIN, true);

        assertThatThrownBy(() -> cu151.iniciar(socio, null, como(admin)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU151-01"));
        assertThat(socios.llamadas).as("ni siquiera pregunta a publicidad").hasValue(0);
    }

    @Test
    @DisplayName("rechaza con 404 un socio que no existe o no esta ACTIVO, sin crear nada")
    void socioInexistente() {
        UUID cliente = usuario();
        assertThatThrownBy(() -> cu151.iniciar(UUID.randomUUID(), null, como(cliente)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(contar("SELECT count(*) FROM conversaciones.conversacion WHERE cliente_id = ?", cliente))
                .isZero();
    }

    @Test
    @DisplayName("reintento desde el mismo producto: el mensaje SISTEMA de contexto se agrega una sola vez")
    void contextoUnaVez() {
        UUID cliente = usuario();
        UUID socio = socios.socio("Socio con catalogo", null);
        UUID producto = socios.producto(socio);

        var c = cu151.iniciar(socio, producto, como(cliente));
        cu151.iniciar(socio, producto, como(cliente));

        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ? AND tipo = 'SISTEMA'",
                        c.conversacionId()))
                .isEqualTo(1);
        var vista = cu151.ver(c.conversacionId(), como(cliente));
        assertThat(vista.ultimaSecuencia()).isEqualTo(1);
        assertThat(vista.ultimoMensaje().tipo()).isEqualTo("SISTEMA");
        assertThat(vista.publicacionOrigenId()).isEqualTo(producto);
    }

    @Test
    @DisplayName("rechaza el contexto de producto en una conversación bloqueada: sin mensajes ni eventos (R0 H-3)")
    void contextoConLaConversacionBloqueada() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID socio = socios.socio("Socio que bloquea", null);
        miembro(socio, atencion, RolDeSocio.ATENCION, true);
        UUID c = cu151.iniciar(socio, null, como(cliente)).conversacionId();
        cu156.bloquear(c, como(atencion));
        int outbox = contar("SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ?", c);
        int feed = contar("SELECT count(*) FROM conversaciones.evento_conversacion WHERE conversacion_id = ?", c);

        for (int i = 0; i < 5; i++) {
            assertThat(cu151.iniciar(socio, socios.producto(socio), como(cliente))
                            .conversacionId())
                    .isEqualTo(c);
        }

        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", c))
                .isZero();
        assertThat(contar("SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ?", c))
                .isEqualTo(outbox);
        assertThat(contar("SELECT count(*) FROM conversaciones.evento_conversacion WHERE conversacion_id = ?", c))
                .isEqualTo(feed);
    }

    @Test
    @DisplayName("rechaza el contexto 31 del minuto con 429 AP-CU152-05: cuenta en el límite de envío (R0 H-3)")
    void contextoRespetaElLimite() {
        UUID cliente = usuario();
        UUID socio = socios.socio("Socio con catalogo", null);
        miembro(socio, usuario(), RolDeSocio.ATENCION, true);
        UUID c = cu151.iniciar(socio, null, como(cliente)).conversacionId();
        for (int i = 0; i < 30; i++) {
            enviarTexto(c, cliente, "mensaje " + i);
        }

        assertThatThrownBy(() -> cu151.iniciar(socio, socios.producto(socio), como(cliente)))
                .isInstanceOf(ErroresDelChat.LimiteDeEnvio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-05"));
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ? AND tipo = 'SISTEMA'",
                        c))
                .isZero();
    }

    @Test
    @DisplayName("rechaza retroceder los contadores de la conversacion en la base (R-CHT-04)")
    void contadoresMonotonos() {
        UUID conversacion = conversacion(usuario(), usuario());
        dslFixtura.execute(
                "UPDATE conversaciones.conversacion SET ultima_secuencia = 3, ultima_version = 3 WHERE id = ?",
                conversacion);
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.conversacion SET ultima_secuencia = 2 WHERE id = ?", conversacion))
                .hasMessageContaining("R-CHT-04");
    }
}
