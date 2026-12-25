package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L3 DINERO-002 (l3l5 H1.S1.M5) · el destino de una transferencia por alias solo resuelve cuando `grupos` devuelve UN
 * usuario; con homónimos `grupos` no devuelve ninguno (ConsultasRepositorio.usuarioDelAlias) y aquí no se adivina una
 * cuenta. Doble de `grupos` declarado (regla 65): contrato `usuarioDelAlias(alias) → Optional<UUID>`, en tres niveles.
 */
class ResolverDestinoTest {

    private static final ContextoSesion CTX = ContextoSesion.de(
            UUID.randomUUID(), "participante", new Traza(UUID.randomUUID().toString()));

    private final CuentasDelDestino cuentas = mock(CuentasDelDestino.class);
    private final HechosDeOtrosServicios grupos = mock(HechosDeOtrosServicios.class);
    private final ResolverDestino destinos = new ResolverDestino(cuentas, grupos);

    @Test
    @DisplayName("correcto · un alias con un solo dueño resuelve a la cuenta de ese usuario")
    void aliasUnico() {
        var usuario = UUID.randomUUID();
        var cuenta = UUID.randomUUID();
        when(grupos.usuarioDelAlias("ana.qr")).thenReturn(Optional.of(usuario));
        when(cuentas.deUsuario(usuario, CTX)).thenReturn(Optional.of(cuenta));

        assertThat(destinos.cuenta("ALIAS", "ana.qr", CTX)).contains(cuenta);
    }

    @Test
    @DisplayName("límite · homónimos (grupos no resuelve) o dueño sin billetera: sin cuenta, y no se consulta otra")
    void homonimosYSinBilletera() {
        when(grupos.usuarioDelAlias("ana.qr")).thenReturn(Optional.empty());
        assertThat(destinos.cuenta("ALIAS", "ana.qr", CTX)).isEmpty();
        verifyNoInteractions(cuentas);

        var usuario = UUID.randomUUID();
        when(grupos.usuarioDelAlias("sin.cuenta")).thenReturn(Optional.of(usuario));
        when(cuentas.deUsuario(usuario, CTX)).thenReturn(Optional.empty());
        assertThat(destinos.cuenta("ALIAS", "sin.cuenta", CTX)).isEmpty();
        verify(cuentas).deUsuario(usuario, CTX);
    }

    @Test
    @DisplayName(
            "inválido · grupos caído: pasa el «no se sabe» (503, AP-CU12-19), no dice que no existe; un GRUPO que no se encuentra manda a pagar la cuota (AP-CU12-24)")
    void gruposCaidoYGrupoIlegible() {
        when(grupos.usuarioDelAlias("ana.qr"))
                .thenThrow(new bo.aportaya.plataforma.dominio.ServicioNoDisponible(
                        bo.aportaya.plataforma.dominio.CodigoError.de(12, 19), "grupos no responde", 5));
        assertThatThrownBy(() -> destinos.cuenta("ALIAS", "ana.qr", CTX))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ServicioNoDisponible.class);
        verifyNoInteractions(cuentas);

        assertThatThrownBy(() -> destinos.cuenta("GRUPO", "no-es-un-uuid", CTX))
                .isInstanceOfSatisfying(
                        bo.aportaya.plataforma.dominio.ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU12-24"));
        verify(cuentas, org.mockito.Mockito.never()).deGrupo(any(), any());
    }
}
