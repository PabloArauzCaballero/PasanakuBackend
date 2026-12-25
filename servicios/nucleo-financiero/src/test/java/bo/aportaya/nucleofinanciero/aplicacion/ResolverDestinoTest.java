package bo.aportaya.nucleofinanciero.aplicacion;

import static bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios.ComoSeLoElige.ALIAS;
import static bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios.ComoSeLoElige.PARTICIPANTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.nucleofinanciero.aplicacion.ResolverDestino.Resuelto;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios.Companero;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios.Cuantas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L3 DINERO-002 (l3l5 H1.S1.M5) y condición 159 · el destino solo resuelve cuando `grupos` identifica a UNA persona; con
 * homónimos no se adivina una cuenta: AP-CU12-20. Doble de `grupos` declarado (regla 65): `companero(como, valor)`.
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
        when(grupos.companero(ALIAS, "ana.qr")).thenReturn(una(usuario));
        when(cuentas.deUsuario(usuario, CTX)).thenReturn(Optional.of(cuenta));

        assertThat(destinos.resolver("ALIAS", "ana.qr", CTX))
                .contains(new Resuelto(cuenta, Optional.of("Ana"), Optional.of("Los lunes")));
    }

    @Test
    @DisplayName("límite · nadie con ese nombre o dueño sin billetera: sin cuenta, y no se consulta otra")
    void nadieYSinBilletera() {
        when(grupos.companero(ALIAS, "ana.qr")).thenReturn(Companero.ninguna());
        assertThat(destinos.resolver("ALIAS", "ana.qr", CTX)).isEmpty();
        verifyNoInteractions(cuentas);

        var usuario = UUID.randomUUID();
        when(grupos.companero(ALIAS, "sin.cuenta")).thenReturn(una(usuario));
        when(cuentas.deUsuario(usuario, CTX)).thenReturn(Optional.empty());
        assertThat(destinos.resolver("ALIAS", "sin.cuenta", CTX)).isEmpty();
        verify(cuentas).deUsuario(usuario, CTX);
    }

    @Test
    @DisplayName(
            "inválido · grupos caído: la falla sube, no se convierte en una cuenta; un GRUPO mal escrito no resuelve")
    void gruposCaidoYGrupoIlegible() {
        when(grupos.companero(ALIAS, "ana.qr")).thenThrow(new IllegalStateException("grupos no responde"));
        assertThatThrownBy(() -> destinos.resolver("ALIAS", "ana.qr", CTX)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(cuentas);

        assertThat(destinos.resolver("GRUPO", "no-es-un-uuid", CTX)).isEmpty();
        verify(cuentas, org.mockito.Mockito.never()).deGrupo(any(), any());
    }

    @Test
    @DisplayName("inválido · más de una persona con ese nombre: AP-CU12-20 y no se mira ninguna cuenta")
    void homonimos() {
        when(grupos.companero(ALIAS, "Ana"))
                .thenReturn(new Companero(Cuantas.VARIAS, Optional.empty(), Optional.empty(), Optional.empty()));

        assertThatThrownBy(() -> destinos.resolver("ALIAS", "Ana", CTX))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU12-20"));
        verifyNoInteractions(cuentas);
    }

    @Test
    @DisplayName(
            "correcto · elegida de la lista va por su participación; una que no es un identificador no se pregunta")
    void porParticipacion() {
        var participacion = UUID.randomUUID().toString();
        var usuario = UUID.randomUUID();
        var cuenta = UUID.randomUUID();
        when(grupos.companero(PARTICIPANTE, participacion)).thenReturn(una(usuario));
        when(cuentas.deUsuario(usuario, CTX)).thenReturn(Optional.of(cuenta));

        assertThat(destinos.resolver("PARTICIPANTE", participacion, CTX))
                .map(Resuelto::cuenta)
                .contains(cuenta);
        assertThat(destinos.resolver("PARTICIPANTE", "Ana", CTX)).isEmpty();
        verify(grupos, org.mockito.Mockito.never()).companero(PARTICIPANTE, "Ana");
    }

    private static Companero una(UUID usuario) {
        return new Companero(Cuantas.UNA, Optional.of(usuario), Optional.of("Ana"), Optional.of("Los lunes"));
    }
}
