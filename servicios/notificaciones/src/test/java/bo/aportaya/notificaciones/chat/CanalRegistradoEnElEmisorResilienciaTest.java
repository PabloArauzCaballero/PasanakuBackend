package bo.aportaya.notificaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S3.M4 del alta del token push: el emisor REAL (consumidor → CU-80 → CU-83 → {@code EnrutadorDePush}) despacha por
 * el canal que registro {@code GestionarCanalPush} y NO por el dado de baja. FCM/APNs son el DOBLE DECLARADO de
 * {@link BaseDePushDelChat} (regla 65). Tres niveles del contrato: correcto (registrado), limite (token rotado) e
 * invalido (baja, o nunca registrado). Tokens y usuarios SINTETICOS.
 */
class CanalRegistradoEnElEmisorResilienciaTest extends BaseDePushDelChat {

    private String registrar(String token) {
        ContextoSesion ctx = ContextoSesion.de(
                destinatario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        tx.executeWithoutResult(e -> canalPush.registrar(token, "ANDROID", ctx));
        return token;
    }

    private void darDeBaja() {
        ContextoSesion ctx = ContextoSesion.de(
                destinatario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        tx.executeWithoutResult(e -> canalPush.darDeBaja(ctx));
    }

    private String nuevoToken() {
        return "tok-registrado-" + UUID.randomUUID();
    }

    private void sinCanalDeLaFixtura() {
        dslFixtura.execute("DELETE FROM notificaciones.canal_vinculado WHERE usuario_id = ?", destinatario);
    }

    private void avisar() {
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), mensaje(UUID.randomUUID()));
        despacharCola();
    }

    @Test
    @DisplayName("Correcto: el token registrado por el alta es el que recibe el push de CU-80")
    void usaElCanalRegistrado() {
        sinCanalDeLaFixtura();
        String token = registrar(nuevoToken());

        avisar();

        assertThat(PROVEEDOR.tokens).containsExactly(token);
    }

    @Test
    @DisplayName("Limite: tras rotar el token, el push va solo al nuevo y nunca al anterior (dado de baja)")
    void rotadoVaAlNuevo() {
        sinCanalDeLaFixtura();
        String viejo = registrar(nuevoToken());
        String nuevo = registrar(nuevoToken());

        avisar();

        assertThat(PROVEEDOR.tokens).containsExactly(nuevo).doesNotContain(viejo);
    }

    @Test
    @DisplayName("Invalido: tras la baja (cierre de sesion) CU-80 no despacha por PUSH al token dado de baja")
    void bajaNoDespacha() {
        sinCanalDeLaFixtura();
        String token = registrar(nuevoToken());
        darDeBaja();

        avisar();

        assertThat(PROVEEDOR.tokens).doesNotContain(token).isEmpty();
    }

    @Test
    @DisplayName("Invalido: sin ningun canal registrado no sale push")
    void sinCanalNoDespacha() {
        sinCanalDeLaFixtura();

        avisar();

        assertThat(PROVEEDOR.tokens).isEmpty();
    }

    @Test
    @DisplayName(
            "Invalido: si FCM rechaza el token registrado, ese canal queda NO_ALCANZABLE y el siguiente aviso no lo usa")
    void tokenRechazadoPorElProveedor() {
        sinCanalDeLaFixtura();
        String token = registrar(nuevoToken());
        PROVEEDOR.responder.set(ProveedorDePush.Estado.TOKEN_INVALIDO);

        avisar();

        assertThat(PROVEEDOR.tokens).containsExactly(token);
        assertThat(dslFixtura.fetchValue(
                        "SELECT estado FROM notificaciones.canal_vinculado WHERE identificador = ?", token))
                .isEqualTo("NO_ALCANZABLE");
    }
}
