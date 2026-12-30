package bo.aportaya.grupos.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.grupos.aplicacion.CU69Enlace;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.EntradaAceptacionInvitacion;
import bo.aportaya.grupos.web.generado.modelo.EntradaEnlaceInvitacion;
import bo.aportaya.grupos.web.generado.modelo.EntradaInvitacion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Las decisiones entre servicios ocurren antes de aceptar la invitación. */
class InvitacionesWebTest {
    private static final String TELEFONO = "+59176543210";
    private static final String SECRETO = "a".repeat(64);
    private static final UUID CLAVE = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    private final UUID grupoId = UUID.randomUUID();
    private final UUID tokenId = UUID.randomUUID();
    private final UUID clave = UUID.randomUUID();
    private final UUID usuarioId = UUID.randomUUID();
    private final ContextoSesion ctx = ContextoSesion.de(
            usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    private final CU69Invitar invitar = mock(CU69Invitar.class);
    private final CU69Enlace enlaces = mock(CU69Enlace.class);
    private final Consultas consultas = mock(Consultas.class);
    private final HechosDeOtrosServicios afuera = mock(HechosDeOtrosServicios.class);
    private final SesionDeLaPeticion sesion = mock(SesionDeLaPeticion.class);
    private final HttpServletRequest peticion = mock(HttpServletRequest.class);
    private final InvitacionesWeb web = new InvitacionesWeb(invitar, enlaces, consultas, afuera, sesion, peticion, 3);

    @BeforeEach
    void sesionAutenticada() {
        when(sesion.actual()).thenReturn(ctx);
    }

    @Test
    void soloEntregaElEnlaceCuandoLaInvitacionFueCreada() {
        var cuerpo = new EntradaInvitacion(TELEFONO, EntradaInvitacion.CanalEnum.ENLACE);
        when(afuera.contactoSuprimidoSiResponde(TELEFONO, "INVITACION_GRUPO", usuarioId))
                .thenReturn(Optional.of(false));
        when(afuera.tokenDeInvitacion(eq(clave), eq(grupoId), eq("ENLACE"), eq(TELEFONO), eq(usuarioId)))
                .thenReturn(new HechosDeOtrosServicios.TokenInvitacion(tokenId, SECRETO, null));
        when(invitar.invitar(any(), eq(ctx))).thenReturn(new CU69Invitar.Resultado(UUID.randomUUID(), "Lista"));

        var salida = web.invitar(grupoId, clave, cuerpo);

        assertThat(salida.getEnlace()).isEqualTo("aportaya://unirse/" + tokenId + "." + SECRETO);
        assertThat(salida.getMensaje()).isEqualTo("Lista");
    }

    @Test
    @DisplayName("Un numero que pidio no recibir cuenta para el tope de quien invita y recibe la misma respuesta")
    void laRespuestaNoDependeDelNumero() {
        var cuerpo = new EntradaInvitacion(TELEFONO, EntradaInvitacion.CanalEnum.ENLACE);
        var invitacion = UUID.randomUUID();
        when(afuera.tokenDeInvitacion(eq(clave), eq(grupoId), eq("ENLACE"), eq(TELEFONO), eq(usuarioId)))
                .thenReturn(new HechosDeOtrosServicios.TokenInvitacion(tokenId, SECRETO, null));
        when(invitar.invitar(any(), eq(ctx))).thenReturn(new CU69Invitar.Resultado(invitacion, "Lista"));

        when(afuera.contactoSuprimidoSiResponde(TELEFONO, "INVITACION_GRUPO", usuarioId))
                .thenReturn(Optional.of(false));
        var comun = web.invitar(grupoId, clave, cuerpo);
        when(afuera.contactoSuprimidoSiResponde(TELEFONO, "INVITACION_GRUPO", usuarioId))
                .thenReturn(Optional.of(true));
        var suprimido = web.invitar(grupoId, clave, cuerpo);

        assertThat(suprimido).isEqualTo(comun);
        assertThat(suprimido.getEnlace()).isNotNull();
        // Las dos pasaron por la emision, que es donde identidad cuenta el tope de la persona.
        verify(afuera, times(2)).tokenDeInvitacion(eq(clave), eq(grupoId), eq("ENLACE"), eq(TELEFONO), eq(usuarioId));
    }

    @Test
    @DisplayName("Al llegar al tope no se crea nada y el rechazo es el mismo para cualquier numero")
    void elTopeNoDependeDelNumero() {
        var cuerpo = new EntradaInvitacion(TELEFONO, EntradaInvitacion.CanalEnum.ENLACE);
        when(afuera.tokenDeInvitacion(any(), any(), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(69, 8), "Alcanzaste el limite diario de invitaciones."));

        for (boolean suprimido : new boolean[] {false, true}) {
            when(afuera.contactoSuprimidoSiResponde(TELEFONO, "INVITACION_GRUPO", usuarioId))
                    .thenReturn(Optional.of(suprimido));
            assertThatThrownBy(() -> web.invitar(grupoId, clave, cuerpo))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU69-08"));
        }
        verify(invitar, never()).invitar(any(), any());
    }

    @Test
    void consultaValidaElSecretoAntesDeMostrarElReglamento() {
        when(enlaces.datosDe(tokenId, ctx)).thenReturn(detalle());
        var cuerpo = new EntradaEnlaceInvitacion(tokenId, SECRETO);

        assertThatThrownBy(() -> web.consultar(cuerpo))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya no es valida");

        when(afuera.enlaceDeInvitacionValido(tokenId, SECRETO, TELEFONO, "NINGUNO"))
                .thenReturn(true);
        var salida = web.consultar(cuerpo);
        assertThat(salida.getGrupoId()).isEqualTo(grupoId);
        assertThat(salida.getReglamento()).isEqualTo("Reglamento visible");
    }

    @Test
    void aceptarExigeTokenRestriccionReputacionYReglamento() {
        when(enlaces.datosDe(tokenId, ctx)).thenReturn(detalle());
        var cuerpo = new EntradaAceptacionInvitacion(tokenId, SECRETO, "hash", true);

        assertThatThrownBy(() -> web.aceptar(CLAVE, cuerpo))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya no es valida");

        when(afuera.enlaceDeInvitacionValido(tokenId, SECRETO, TELEFONO, "BASICO"))
                .thenReturn(true);
        when(afuera.restriccion(usuarioId)).thenReturn(new HechosDeOtrosServicios.Restriccion(true, BigDecimal.TEN));
        assertThatThrownBy(() -> web.aceptar(CLAVE, cuerpo))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("restricción");

        // garantia caida: tampoco entra, pero no se le atribuye una restriccion.
        when(afuera.restriccion(usuarioId)).thenReturn(HechosDeOtrosServicios.Restriccion.sinConfirmar());
        assertThatThrownBy(() -> web.aceptar(CLAVE, cuerpo))
                .isInstanceOfSatisfying(
                        ServicioNoDisponible.class, e -> assertThat(e.codigo()).hasToString("AP-CU68-21"))
                .hasMessageNotContaining("restricción");

        when(afuera.restriccion(usuarioId)).thenReturn(new HechosDeOtrosServicios.Restriccion(false, BigDecimal.ZERO));
        // Etapa minima del grupo (2026-10-30): MEDIA. Con 499.99 se esta en BAJA y no se entra.
        when(consultas.condicionesDeIngreso(grupoId, ctx))
                .thenReturn(EtapasDePrueba.grupo(grupoId, EtapasDePrueba.MEDIA, 3, "10.00"));
        when(afuera.etapaDe(usuarioId)).thenReturn(EtapasDePrueba.con("499.99"));
        assertThatThrownBy(() -> web.aceptar(CLAVE, cuerpo))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("etapa")
                .satisfies(e -> {
                    assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU68-03");
                    assertThat(((ErrorDeNegocio) e).detalle()).containsEntry("etapaMinima", "MEDIA");
                });

        when(afuera.etapaDe(usuarioId)).thenReturn(EtapasDePrueba.con("500.00"));
        when(afuera.reputacion(usuarioId)).thenReturn(new HechosDeOtrosServicios.Reputacion(true, BigDecimal.TEN));
        cuerpo.setAceptaReglamento(false);
        assertThatThrownBy(() -> web.aceptar(CLAVE, cuerpo))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("reglamento");

        cuerpo.setAceptaReglamento(true);
        UUID participanteId = UUID.randomUUID();
        when(peticion.getRemoteAddr()).thenReturn("127.0.0.1");
        when(enlaces.aceptar(tokenId, CLAVE, "hash", "127.0.0.1", BigDecimal.TEN, ctx))
                .thenReturn(new CU69Enlace.Aceptada(grupoId, participanteId));
        assertThat(web.aceptar(CLAVE, cuerpo).getParticipanteId()).isEqualTo(participanteId);
    }

    private CU69Enlace.Detalle detalle() {
        return new CU69Enlace.Detalle(
                grupoId,
                TELEFONO,
                UUID.randomUUID(),
                "Grupo",
                BigDecimal.TEN,
                "BOB",
                "MENSUAL",
                "BASICO",
                BigDecimal.TEN,
                UUID.randomUUID(),
                "Reglamento visible",
                "hash");
    }
}
