package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-158 contra PostgreSQL real. El 403 sin permiso de moderar esta en CU158PermisoDeModerarWebTest. */
class CU158DenunciasTest extends BaseDelChat {

    @Test
    @DisplayName(
            "Dado un mensaje del socio que el cliente recibió · Cuando el cliente lo denuncia por acoso dos veces ·"
                    + " Entonces la segunda vez recibe 409 AP-CU158-02 y hay una sola denuncia")
    void dobleDenuncia() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "contenido ofensivo sintetico");

        var d = cu158.denunciar(c, m, "ACOSO", "me insulto", como(cliente));

        assertThat(d.estado()).isEqualTo("ABIERTA");
        assertThatThrownBy(() -> cu158.denunciar(c, m, "ACOSO", null, como(cliente)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU158-02"));
        assertThat(contar("SELECT count(*) FROM conversaciones.denuncia_mensaje WHERE mensaje_chat_id = ?", m))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_chat WHERE id = ? AND estado_moderacion = 'EN_REVISION'",
                        m))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.evento_dominio WHERE tipo = 'conversaciones.mensaje_denunciado'
                        AND agregado_id = ? AND payload::text NOT LIKE '%insulto%'""",
                        m))
                .as("un evento, sin el detalle de la denuncia")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un mensaje propio · Cuando la autora lo denuncia · Entonces recibe 422 AP-CU158-01")
    void propio() {
        UUID cliente = usuario();
        UUID c = conversacion(cliente, usuario());
        UUID m = enviarTexto(c, cliente, "mio");

        assertThatThrownBy(() -> cu158.denunciar(c, m, "SPAM", null, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU158-01"));
    }

    @Test
    @DisplayName("rechaza la denuncia de un colega del mismo lado con 422 AP-CU158-01: sin denuncia y el mensaje"
            + " sigue VISIBLE (R0 H-4)")
    void mismoLado() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID colega = usuario();
        UUID socio = socios.socio("Socio con dos personas", null);
        miembro(socio, atencion, RolDeSocio.ATENCION, true);
        miembro(socio, colega, RolDeSocio.ADMIN, true);
        UUID c = cu151.iniciar(socio, null, como(cliente)).conversacionId();
        UUID m = enviarTexto(c, atencion, "respuesta del socio");

        assertThatThrownBy(() -> cu158.denunciar(c, m, "SPAM", null, como(colega)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU158-01"));
        assertThat(contar("SELECT count(*) FROM conversaciones.denuncia_mensaje WHERE mensaje_chat_id = ?", m))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.mensaje_chat WHERE id = ? AND estado_moderacion = 'VISIBLE'",
                        m))
                .isEqualTo(1);
        assertThat(cu158.denunciar(c, m, "SPAM", null, como(cliente)).estado())
                .as("quien lo recibio si lo puede denunciar")
                .isEqualTo("ABIERTA");
    }

    @Test
    @DisplayName("rechaza denunciar un mensaje ya purgado (R-CHT-01) sin dejar denuncia (R0 §5.2, R1 N-1)")
    void purgado() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        reloj.fijar(Instant.now().minus(Duration.ofDays(731)));
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "mensaje de hace dos anos");
        reloj.fijar(Instant.now());
        retencion.correr();

        assertThatThrownBy(() -> cu158.denunciar(c, m, "ACOSO", null, como(cliente)))
                .hasMessageContaining("R-CHT-01");
        assertThat(contar("SELECT count(*) FROM conversaciones.denuncia_mensaje WHERE mensaje_chat_id = ?", m))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dada una denuncia abierta · Cuando un moderador la resuelve como procedente · Entonces el mensaje queda"
                    + " RETIRADO y los dos lados reciben MENSAJE_RETIRADO")
    void procedente() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID moderador = usuario();
        UUID c = conversacion(cliente, atencion);
        enviarTexto(c, cliente, "antes 1");
        enviarTexto(c, atencion, "antes 2");
        UUID m = enviarTexto(c, atencion, "el denunciado");
        enviarTexto(c, cliente, "despues 1");
        var d = cu158.denunciar(c, m, "FRAUDE", "pidio pago por fuera", como(cliente));

        var pagina = cu158.listar("ABIERTA", 50, null, "198.51.100.4", como(moderador));
        var paraModerar = pagina.elementos().stream()
                .filter(e -> e.denuncia().denunciaId().equals(d.denunciaId()))
                .findFirst()
                .orElseThrow();
        assertThat(paraModerar.mensaje().texto()).isEqualTo("el denunciado");
        assertThat(paraModerar.detalle()).isEqualTo("pidio pago por fuera");
        assertThat(paraModerar.contexto())
                .extracting(v -> v.texto())
                .containsExactly("antes 1", "antes 2", "despues 1");
        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?
                        AND usuario_afectado_id = ? AND justificacion = ?""",
                        moderador,
                        atencion,
                        "moderacion denuncia " + d.denunciaId()))
                .as("la lectura del moderador deja rastro")
                .isEqualTo(1);

        var resuelta =
                cu158.resolver(d.denunciaId(), "PROCEDENTE", "pide pagos fuera de la plataforma", como(moderador));

        assertThat(resuelta.estado()).isEqualTo("PROCEDENTE");
        assertThat(resuelta.resueltaEn()).isNotNull();
        assertThat(eventos(c, "MENSAJE_RETIRADO")).isEqualTo(1);
        for (UUID lado : new UUID[] {cliente, atencion}) {
            var visto = cu152.listar(c, null, null, 10, como(lado)).elementos().stream()
                    .filter(v -> v.mensajeId().equals(m))
                    .findFirst()
                    .orElseThrow();
            assertThat(visto.estado()).isEqualTo("RETIRADO");
            assertThat(visto.texto()).isNull();
        }
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.evento_dominio WHERE tipo = 'conversaciones.evento_publicado'
                        AND payload->>'tipoEvento' = 'MENSAJE_RETIRADO' AND agregado_id = ?""",
                        c))
                .as("el evento publicado llega al tiempo real para los dos lados")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza resolver dos veces (AP-CU158-03); improcedente devuelve el mensaje a VISIBLE (R-CHT-01: el"
            + " contenido no cambia)")
    void yaResuelta() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID moderador = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "dudoso");
        var d = cu158.denunciar(c, m, "OTRO", null, como(cliente));

        cu158.resolver(d.denunciaId(), "IMPROCEDENTE", "no hay agravio", como(moderador));

        assertThatThrownBy(() -> cu158.resolver(d.denunciaId(), "PROCEDENTE", "cambio de idea", como(moderador)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU158-03"));
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.mensaje_chat WHERE id = ? AND estado_moderacion = 'VISIBLE'
                        AND texto = 'dudoso'""",
                        m))
                .isEqualTo(1);
        assertThatThrownBy(() -> cu158.resolver(UUID.randomUUID(), "PROCEDENTE", "x", como(moderador)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu158.denunciar(c, m, "SPAM", null, como(usuario())))
                .as("un extrano no denuncia: 404")
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }
}
