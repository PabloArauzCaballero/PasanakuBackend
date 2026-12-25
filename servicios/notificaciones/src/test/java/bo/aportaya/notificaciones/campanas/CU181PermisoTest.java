package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AplicarPermisoDeMarketing;
import bo.aportaya.notificaciones.aplicacion.AplicarPermisoDeMarketing.PermisoCambiado;
import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-181 · el permiso que llega de {@code identidad}, con el rol {@code svc_notificaciones} y PostgreSQL real. */
class CU181PermisoTest extends BaseDeCampanas {

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private <T> T enTransaccion(Supplier<T> paso) {
        return new TransactionTemplate(transacciones).execute(t -> paso.get());
    }

    private boolean aplicar(UUID evento, UUID persona, boolean otorgado, OffsetDateTime cuando) {
        var permisos = new AplicarPermisoDeMarketing(datos, destinatarios, "notificaciones");
        return enTransaccion(() ->
                permisos.aplicar(new PermisoCambiado(evento, persona, "PUSH", otorgado, "v1", cuando), sistema()));
    }

    @Test
    @DisplayName(
            "Dado una persona que permitió los avisos · Cuando los retira · Entonces su constancia queda con fecha de retiro y deja de recibirlos")
    void permiso() {
        UUID p = persona();
        telefono(p, "ANDROID");
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        assertThat(gestion.alcance("TODOS", autora)).isZero();

        UUID evento = UUID.randomUUID();
        assertThat(aplicar(evento, p, true, ahora)).isTrue();
        assertThat(aplicar(evento, p, true, ahora)).isFalse();
        assertThat(gestion.alcance("TODOS", autora)).isEqualTo(1);

        assertThat(aplicar(UUID.randomUUID(), p, false, ahora)).isTrue();
        assertThat(gestion.alcance("TODOS", autora)).isZero();
        // Un «si» anterior que llega tarde no revive el permiso retirado.
        assertThat(aplicar(UUID.randomUUID(), p, true, ahora.minusSeconds(1))).isFalse();
        assertThat(gestion.alcance("TODOS", autora)).isZero();
    }

    @Test
    @DisplayName(
            "Dada la política sembrada como provisoria · Cuando alguien la cambia · Entonces queda decidida y la anterior no se borra")
    void politica() {
        assertThat(gestion.politica(autora).provisoria()).isTrue();
        gestion.definirPolitica(new PoliticaDeMarketing(LocalTime.of(21, 0), LocalTime.of(8, 0), 1, 7, true), autora);
        assertThat(gestion.politica(autora).provisoria()).isFalse();
        assertThat(gestion.politica(autora).maximoEnvios()).isEqualTo(1);
        assertThat(fixtura.fetchCount(
                        org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("notificaciones", "politica_marketing"))))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza · R-AUD-01 · la politica que rigio un envio no se puede cambiar ni borrar")
    void laPoliticaSoloAgrega() {
        for (String cambio : new String[] {
            "UPDATE notificaciones.politica_marketing SET maximo_envios = 9",
            "DELETE FROM notificaciones.politica_marketing"
        }) {
            assertThatThrownBy(() -> fixtura.execute(cambio)).as(cambio).hasStackTraceContaining("politica_marketing");
        }
    }
}
