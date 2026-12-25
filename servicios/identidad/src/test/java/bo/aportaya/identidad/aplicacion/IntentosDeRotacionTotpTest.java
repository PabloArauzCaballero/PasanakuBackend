package bo.aportaya.identidad.aplicacion;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

class IntentosDeRotacionTotpTest {
    private final Datos datos = mock(Datos.class);
    private final AccesoRepositorio accesos = mock(AccesoRepositorio.class);
    private final UsuarioRepositorio usuarios = mock(UsuarioRepositorio.class);
    private final VerificadorTotp verificador = mock(VerificadorTotp.class);
    private final Outbox outbox = mock(Outbox.class);
    private final CodigosDeRespaldo respaldos = mock(CodigosDeRespaldo.class);
    private final PlatformTransactionManager gestor = mock(PlatformTransactionManager.class);
    private final TransactionStatus estado = mock(TransactionStatus.class);
    private final DSLContext dsl = mock(DSLContext.class);
    private final UUID usuario = UUID.randomUUID(), intento = UUID.randomUUID();
    private final ContextoSesion ctx =
            ContextoSesion.de(usuario, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    private IntentosDeRotacionTotp guard;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        when(datos.conContexto(any(), any()))
                .thenAnswer(i -> ((Function<DSLContext, Object>) i.getArgument(1)).apply(dsl));
        when(gestor.getTransaction(any())).thenReturn(estado);
        when(accesos.registrarIntento(eq(dsl), any(), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(intento);
        guard = new IntentosDeRotacionTotp(
                datos,
                accesos,
                usuarios,
                verificador,
                Reloj.fijo(Instant.parse("2026-12-12T12:00:00Z")),
                outbox,
                respaldos,
                gestor,
                5,
                Duration.ofMinutes(30));
    }

    @Test
    void codigoValidoSeRegistraSinBloqueo() {
        when(verificador.validar(usuario, "123456")).thenReturn(true);
        guard.exigir("123456", ctx);
        verify(accesos).cerrarIntento(dsl, intento, true, null);
        verify(accesos, never()).bloquear(any(), any(), any(), any());
        verify(gestor).commit(estado);
    }

    @Test
    void rechazoConfirmaElIntentoAntesDeLanzar() {
        when(accesos.fallidosConsecutivos(any(), any(), any())).thenReturn(4);
        assertThatThrownBy(() -> guard.exigir("000000", ctx)).isInstanceOf(ErrorDeNegocio.class);
        var orden = inOrder(accesos, verificador, gestor);
        orden.verify(accesos).serializarPorUsuario(dsl, usuario);
        orden.verify(verificador).validar(usuario, "000000");
        orden.verify(accesos).cerrarIntento(dsl, intento, false, "TOKEN_VENCIDO");
        orden.verify(gestor).commit(estado);
        verify(gestor, never()).rollback(any());
    }

    @Test
    void elTopeConfiguradoBloqueaYEmiteEnLaMismaTransaccion() {
        when(accesos.fallidosConsecutivos(any(), any(), any())).thenReturn(5);
        assertThatThrownBy(() -> guard.exigir("000000", ctx))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> org.assertj.core.api.Assertions.assertThat(
                                e.codigo().valor())
                        .isEqualTo("AP-CU04-05"));
        verify(accesos).bloquear(eq(dsl), eq(usuario), eq(Duration.ofMinutes(30)), any());
        verify(outbox).emitir(eq(dsl), any());
        verify(gestor).commit(estado);
    }

    @Test
    void bloqueadoNoPuedeProbarOtroCodigo() {
        when(usuarios.tieneBloqueoVigente(any(), any(), any())).thenReturn(true);
        assertThatThrownBy(() -> guard.exigir("123456", ctx))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> org.assertj.core.api.Assertions.assertThat(
                                e.codigo().valor())
                        .isEqualTo("AP-CU04-02"));
        verifyNoInteractions(verificador);
        verify(accesos, never()).registrarIntento(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void elFalloTecnicoRevierteEnLugarDeInventarIntentosIncorrectos() {
        when(verificador.validar(any(), any())).thenThrow(new IllegalStateException("fallo sintetico"));
        assertThatThrownBy(() -> guard.exigir("123456", ctx)).isInstanceOf(IllegalStateException.class);
        verify(gestor).rollback(estado);
        verify(gestor, never()).commit(any());
    }

    @Test
    void elContadorUsaTransaccionIndependiente() {
        when(verificador.validar(any(), any())).thenReturn(true);
        guard.exigir("123456", ctx);
        verify(gestor)
                .getTransaction(
                        argThat(d -> d.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
    }
}
