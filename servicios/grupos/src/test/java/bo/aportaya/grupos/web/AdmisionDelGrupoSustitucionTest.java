package bo.aportaya.grupos.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.PedirSustitucion;
import bo.aportaya.grupos.aplicacion.SustituirAdministrador;
import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.dominio.SustitucionDeAdministrador;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.EntradaSustitucionAdministrador;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Frontera de la sustitución de administrador: que el entrante esté habilitado como organizador lo contesta
 * quien lo sabe (otro servicio) ANTES de la transacción. Doble del puerto en sus tres niveles: afirma, niega y falla.
 */
class AdmisionDelGrupoSustitucionTest {
    private static final UUID GRUPO = UUID.randomUUID();
    private static final UUID NUEVO = UUID.randomUUID();
    private static final UUID CLAVE = UUID.randomUUID();

    private static final UUID PEDIDO = UUID.randomUUID();

    private PedirSustitucion pedidos;
    private SustituirAdministrador sustitucion;
    private HechosDeOtrosServicios afuera;
    private AdmisionDelGrupo adaptador;
    private ContextoSesion backoffice;
    private EntradaSustitucionAdministrador cuerpo;

    @BeforeEach
    void armar() {
        pedidos = mock(PedirSustitucion.class);
        sustitucion = mock(SustituirAdministrador.class);
        afuera = mock(HechosDeOtrosServicios.class);
        adaptador = new AdmisionDelGrupo(
                mock(CU68AceptarIngreso.class),
                pedidos,
                sustitucion,
                afuera,
                mock(bo.aportaya.grupos.aplicacion.Consultas.class));
        backoffice = ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        cuerpo = new EntradaSustitucionAdministrador();
        cuerpo.setNuevoAdministradorId(NUEVO);
        cuerpo.setMotivo("Habilitación revocada");
    }

    @Test
    void entranteConKycSuficienteQuedaPedidoYNoSeSustituye() {
        when(afuera.nivelDeKyc(NUEVO)).thenReturn("BASICO");
        var pedido = new PedidoDeSustitucion(
                PEDIDO,
                GRUPO,
                UUID.randomUUID(),
                UUID.randomUUID(),
                CLAVE,
                "Habilitación revocada",
                backoffice.usuarioId(),
                OffsetDateTime.now(),
                UUID.randomUUID(),
                java.util.Optional.empty(),
                java.time.OffsetDateTime.parse("2026-12-28T12:00:00Z"));
        when(pedidos.dejar(any(), any())).thenReturn(pedido);

        var salida = adaptador.pedirSustitucion(GRUPO, CLAVE, cuerpo, backoffice);

        assertThat(salida.getId()).isEqualTo(PEDIDO);
        assertThat(salida.getSolicitadaPor()).isEqualTo(backoffice.usuarioId());
        verifyNoInteractions(sustitucion);
    }

    @Test
    void alAprobarSeVuelveAPreguntarPorLaIdentidadYDevuelveElRegistro() {
        when(pedidos.entranteDelPedido(GRUPO, PEDIDO, backoffice)).thenReturn(NUEVO);
        when(afuera.nivelDeKyc(NUEVO)).thenReturn("BASICO");
        var registro = new SustitucionDeAdministrador(
                UUID.randomUUID(),
                GRUPO,
                UUID.randomUUID(),
                UUID.randomUUID(),
                PEDIDO,
                "Habilitación revocada",
                backoffice.usuarioId(),
                "participante=x;cupos=1:ASIGNADO",
                OffsetDateTime.now(),
                UUID.randomUUID());
        when(sustitucion.aprobar(GRUPO, PEDIDO, backoffice)).thenReturn(registro);

        var salida = adaptador.aprobarSustitucion(GRUPO, PEDIDO, backoffice);

        assertThat(salida.getId()).isEqualTo(registro.id());
        assertThat(salida.getObligacionesConservadas()).isEqualTo("participante=x;cupos=1:ASIGNADO");
    }

    @Test
    void entranteSinKycSuficienteSeRechazaAlPedirYAlAprobar() {
        when(pedidos.entranteDelPedido(GRUPO, PEDIDO, backoffice)).thenReturn(NUEVO);
        when(afuera.nivelDeKyc(NUEVO)).thenReturn("NINGUNO");

        assertThatThrownBy(() -> adaptador.pedirSustitucion(GRUPO, CLAVE, cuerpo, backoffice))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("identidad verificada");
        verifyNoInteractions(pedidos);
        assertThatThrownBy(() -> adaptador.aprobarSustitucion(GRUPO, PEDIDO, backoffice))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("identidad verificada");
        verifyNoInteractions(sustitucion);
    }

    @Test
    void siElServicioDeIdentidadFallaNoSeSustituyeNiSeTragaElError() {
        when(pedidos.entranteDelPedido(GRUPO, PEDIDO, backoffice)).thenReturn(NUEVO);
        when(afuera.nivelDeKyc(NUEVO)).thenThrow(new IllegalStateException("sin respuesta"));

        assertThatThrownBy(() -> adaptador.aprobarSustitucion(GRUPO, PEDIDO, backoffice))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(sustitucion);
    }

    @Test
    void laListaDiceAQuienNoPuedeDecidirPorQue() {
        UUID entra = UUID.randomUUID();
        var filas = java.util.List.of(
                pendiente(backoffice.usuarioId(), entra),
                pendiente(UUID.randomUUID(), backoffice.usuarioId()),
                pendiente(UUID.randomUUID(), entra));
        when(pedidos.pendientes(any(), any(), org.mockito.ArgumentMatchers.eq(4), any()))
                .thenReturn(filas);

        var pagina = adaptador.sustitucionesPendientes(
                new bo.aportaya.plataforma.web.CursorDePagina(null, null), 3, backoffice);

        assertThat(pagina.getItems())
                .extracting(p -> String.valueOf(p.getImpedimento()))
                .containsExactly("LA_PEDISTE", "TENES_PARTE", "null");
        assertThat(pagina.getProximoDespuesDeId()).isNull();
    }

    private static bo.aportaya.grupos.dominio.SustitucionQueEspera pendiente(UUID pidio, UUID entra) {
        var pedido = new PedidoDeSustitucion(
                UUID.randomUUID(),
                GRUPO,
                UUID.randomUUID(),
                UUID.randomUUID(),
                CLAVE,
                "No responde",
                pidio,
                OffsetDateTime.now(),
                UUID.randomUUID(),
                java.util.Optional.empty(),
                java.time.OffsetDateTime.parse("2026-12-28T12:00:00Z"));
        return new bo.aportaya.grupos.dominio.SustitucionQueEspera(pedido, "Grupo", UUID.randomUUID(), entra);
    }
}
