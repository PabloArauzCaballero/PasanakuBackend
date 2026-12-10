package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.EmitirTokenDeInvitacion;
import bo.aportaya.identidad.dominio.puertos.MembresiaEnGrupos;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * F1.L4.M19 · IDCU-SEG-093 — quien emite una invitacion tiene que ser integrante vigente de ESE grupo. Autorizacion negativa
 * en los tres niveles del contrato con grupos (pacto identidad-grupos-pertenencia v2): integrante, integrante de OTRO grupo y
 * grupos sin respuesta. El doble de {@code grupos} es declarado ({@link MembresiaEnGrupos}); el cliente real contra el pacto
 * es {@code GruposPorHttpPactoContratoTest}.
 */
class CU69EmisorMiembroTest {

    private static final UUID GRUPO_X = UUID.fromString("e0000000-0000-4000-8000-0000000000a1");
    private static final UUID GRUPO_Y = UUID.fromString("e0000000-0000-4000-8000-0000000000a2");
    private static final UUID EMISOR = UUID.fromString("e0000000-0000-4000-8000-0000000000b1");

    private static ContextoSesion ctx() {
        return ContextoSesion.de(
                EMISOR, "ORGANIZADOR", new Traza(UUID.randomUUID().toString()));
    }

    private static EmitirTokenDeInvitacion con(MembresiaEnGrupos grupos) {
        return new EmitirTokenDeInvitacion(
                null, Reloj.delSistema(), Ids.seguros(), new SecretoDeInvitacion("x".repeat(40)), grupos);
    }

    private static MembresiaEnGrupos integranteDe(Map<UUID, Set<UUID>> gruposPorEmisor) {
        return (grupo, usuario) ->
                gruposPorEmisor.getOrDefault(usuario, Set.of()).contains(grupo);
    }

    @Test
    @DisplayName("correcto: un integrante vigente del grupo X emite una invitacion a X")
    void integrante() {
        var emitir = con(integranteDe(Map.of(EMISOR, Set.of(GRUPO_X))));
        assertThatCode(() -> emitir.exigirMiembro(GRUPO_X, ctx())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("limite: integrante del grupo Y que invita a X, y quien no pertenece a ninguno: 403")
    void integranteDeOtroGrupoONinguno() {
        var deY = con(integranteDe(Map.of(EMISOR, Set.of(GRUPO_Y))));
        assertThatThrownBy(() -> deY.exigirMiembro(GRUPO_X, ctx())).isInstanceOf(AccessDeniedException.class);
        var deNinguno = con(integranteDe(Map.of()));
        assertThatThrownBy(() -> deNinguno.exigirMiembro(GRUPO_X, ctx())).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName(
            "invalido: sin grupo, con grupos sin respuesta (el cliente responde no) o sin adaptador, falla cerrado")
    void fallaCerrado() {
        var sinRespuesta = con((grupo, usuario) -> false);
        assertThatThrownBy(() -> sinRespuesta.exigirMiembro(GRUPO_X, ctx())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> sinRespuesta.exigirMiembro(null, ctx())).isInstanceOf(AccessDeniedException.class);
        var sinPuerto = con(null);
        assertThatThrownBy(() -> sinPuerto.exigirMiembro(GRUPO_X, ctx())).isInstanceOf(AccessDeniedException.class);
    }
}
