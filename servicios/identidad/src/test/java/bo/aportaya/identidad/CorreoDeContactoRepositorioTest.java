package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CorreoDeContacto;
import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradoDeContacto;
import bo.aportaya.plataforma.dominio.CifradoDeContacto.Cifrado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Identidad publica el correo confirmado para que notificaciones pueda escribirle a la persona. Rol real svc_identidad. */
class CorreoDeContactoRepositorioTest extends BaseDeAccesoDeOperador {

    private static final String LLAVE = "1:llave-de-contacto-solo-para-pruebas-01";

    private final CorreoDeContacto contacto = conLlave(LLAVE);

    @Test
    @DisplayName("publica una sola vez el correo confirmado, cifrado y atado a la persona, tambien si confirmo antes")
    void publicaUnaVez() {
        UUID confirmado = confirmarSuCorreo("+59176198001");
        UUID sinConfirmar = operadorSinAutenticador("+59176198002");
        String correo = correoDe(confirmado);

        var replicas = List.of(
                CompletableFuture.runAsync(() -> correrTodo(contacto)),
                CompletableFuture.runAsync(() -> correrTodo(contacto)));
        replicas.forEach(CompletableFuture::join);
        correrTodo(contacto);

        assertThat(publicados(confirmado)).isEqualTo(1);
        assertThat(publicados(sinConfirmar)).isZero();
        assertThat(carga(confirmado, "correoCifrado")).startsWith("enc:v1:");
        assertThat(contar(
                        "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND payload::text LIKE ?",
                        confirmado,
                        "%" + correo + "%"))
                .as("el correo no queda en claro")
                .isZero();
        assertThat(leer(confirmado)).isEqualTo(correo.toLowerCase(java.util.Locale.ROOT));
    }

    @Test
    @DisplayName(
            "si el correo cambia y nadie lo confirmo, publica que ya no hay correo; al confirmarlo publica el nuevo")
    void correoCambiado() {
        UUID usuario = confirmarSuCorreo("+59176198003");
        correrTodo(contacto);

        siembra.execute("UPDATE identidad.usuario SET correo = ? WHERE id = ?", usuario + "@nuevo.example", usuario);
        sincronizar(contacto, usuario);

        assertThat(publicados(usuario)).isEqualTo(2);
        assertThat(carga(usuario, "correoCifrado")).isEmpty();
        correrTodo(contacto);
        assertThat(publicados(usuario)).as("sin prueba nueva no se publica").isEqualTo(2);

        completarInvitacionDeClave(usuario);
        correrTodo(contacto);
        assertThat(publicados(usuario)).isEqualTo(3);
        assertThat(leer(usuario)).isEqualTo(usuario + "@nuevo.example");
    }

    @Test
    @DisplayName("sin llave no publica ni marca, y al cargarla salen los que faltaban; una llave corta no arranca")
    void sinLlave() {
        UUID usuario = confirmarSuCorreo("+59176198004");
        CorreoDeContacto apagado = conLlave("");
        assertThat(apagado.encendido()).isFalse();
        sincronizar(apagado, usuario);
        assertThat(publicados(usuario)).isZero();

        correrTodo(contacto);
        assertThat(publicados(usuario)).isEqualTo(1);
        assertThatThrownBy(() -> conLlave("1:corta")).hasMessageContaining("CONTACTO_LLAVES");
    }

    private UUID confirmarSuCorreo(String telefono) {
        UUID usuario = operadorSinAutenticador(telefono);
        completarInvitacionDeClave(usuario);
        return usuario;
    }

    private void completarInvitacionDeClave(UUID usuario) {
        emitirComoServicio(usuario, AlcanceDeCuenta.CLAVE);
        assertThat(completarComoServicio(correo.ultimoToken(), "clave-nueva-" + UUID.randomUUID(), null, null)
                        .exito())
                .isTrue();
    }

    private void correrTodo(CorreoDeContacto con) {
        Optional<UUID> ultimo = Optional.of(new UUID(0, 0));
        while (ultimo.isPresent()) {
            UUID desde = ultimo.get();
            ultimo = comoServicio(() -> con.publicarTanda(desde, 2, sistema()));
        }
    }

    private void sincronizar(CorreoDeContacto con, UUID usuario) {
        comoServicio(() -> new Datos(dsl).conContexto(sistema(), d -> {
            con.sincronizar(d, usuario, sistema().traza());
            return null;
        }));
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private static CorreoDeContacto conLlave(String llave) {
        return new CorreoDeContacto(
                new Datos(dsl), PiezasDeOperador.correos(), new Outbox("identidad"), Reloj.delSistema(), llave, "1");
    }

    private String leer(UUID usuario) {
        int version = Integer.parseInt(carga(usuario, "versionLlave"));
        return new CifradoDeContacto(LLAVE, "1")
                .descifrar(usuario, new Cifrado(version, carga(usuario, "correoCifrado")));
    }

    private int publicados(UUID usuario) {
        return contar(
                "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                usuario,
                CorreoDeContacto.EVENTO);
    }

    private String carga(UUID usuario, String campo) {
        return (String) siembra.fetchValue(
                "SELECT payload->>? FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = ? ORDER BY (payload->>'vigenteDesde')::timestamptz DESC LIMIT 1",
                campo,
                usuario,
                CorreoDeContacto.EVENTO);
    }
}
