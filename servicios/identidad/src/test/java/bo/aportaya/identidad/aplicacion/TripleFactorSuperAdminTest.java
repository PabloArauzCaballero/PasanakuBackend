package bo.aportaya.identidad.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Synthetic data. These unit tests exercise the policy, not email delivery or the real TOTP adapter. */
class TripleFactorSuperAdminTest {
    private final UUID usuario = UUID.randomUUID();
    private final DSLContext dsl = mock(DSLContext.class);
    private final DesafioDeFactor desafio = mock(DesafioDeFactor.class);
    private final CorreoDeAccesoRepositorio correos = mock(CorreoDeAccesoRepositorio.class);
    private final TripleFactorSuperAdmin triple = new TripleFactorSuperAdmin(desafio, correos);

    @BeforeEach
    void preparar() {
        when(correos.correoVerificadoDe(dsl, usuario)).thenReturn(Optional.of("sintetico@example.test"));
    }

    private EntradaAutenticacion entrada(Optional<String> correo, Optional<String> totp) {
        return new EntradaAutenticacion(
                "sintetico@example.test",
                "clave-prueba".toCharArray(),
                "huella",
                "WEB",
                "127.0.0.1",
                "prueba",
                UUID.randomUUID().toString(),
                totp,
                false,
                Duration.ofMinutes(15),
                correo);
    }

    @Test
    void ambosFactoresVerificadosPermitenContinuar() {
        when(desafio.validar(usuario, "CORREO", "123456")).thenReturn(true);
        when(desafio.validar(usuario, "TOTP", "654321")).thenReturn(true);
        assertThat(triple.verificar(
                        dsl, usuario, entrada(Optional.of("123456"), Optional.of("654321")), Optional.of("TOTP"), true))
                .isEmpty();
    }

    @Test
    void dispositivoConfiableTambienExigeCorreo() {
        when(desafio.entregaPorCorreoConfirmada(usuario)).thenReturn(true);
        var resultado = triple.verificar(
                        dsl, usuario, entrada(Optional.empty(), Optional.of("654321")), Optional.of("TOTP"), true)
                .orElseThrow();
        assertThat(resultado.exitoso()).isFalse();
        assertThat(resultado.codigo().orElseThrow().valor()).isEqualTo("AP-CU04-13");
        verify(desafio).emitir(usuario, "CORREO", "sintetico@example.test");
        verify(desafio, never()).validar(any(), anyString(), anyString());
    }

    @Test
    void correoEquivocadoNoVerificaTotp() {
        var resultado = triple.verificar(
                        dsl, usuario, entrada(Optional.of("123456"), Optional.of("654321")), Optional.of("TOTP"), false)
                .orElseThrow();
        assertThat(resultado.exitoso()).isFalse();
        verify(desafio, never()).validar(usuario, "TOTP", "654321");
    }

    @Test
    void correoCorrectoSinTotpCorrectoNoAbreSesion() {
        when(desafio.validar(usuario, "CORREO", "123456")).thenReturn(true);
        assertThat(triple.verificar(
                                dsl,
                                usuario,
                                entrada(Optional.of("123456"), Optional.of("000000")),
                                Optional.of("TOTP"),
                                false)
                        .orElseThrow()
                        .exitoso())
                .isFalse();
    }

    @Test
    void codigoCorreoSinAutenticadorNoConsumeCorreo() {
        assertThat(triple.verificar(
                                dsl,
                                usuario,
                                entrada(Optional.of("123456"), Optional.empty()),
                                Optional.of("TOTP"),
                                false)
                        .orElseThrow()
                        .exitoso())
                .isFalse();
        verify(desafio, never()).validar(any(), anyString(), anyString());
    }

    @Test
    void respaldoNoSustituyeElTotpConfirmado() {
        assertThat(triple.verificar(
                                dsl,
                                usuario,
                                entrada(Optional.of("123456"), Optional.of("654321")),
                                Optional.of("RESPALDO"),
                                false)
                        .orElseThrow()
                        .exitoso())
                .isFalse();
        verifyNoInteractions(desafio);
    }

    @Test
    void fallaDelCorreoNoPrometeEntregaNiAbreSesion() {
        var resultado = triple.verificar(
                        dsl, usuario, entrada(Optional.empty(), Optional.empty()), Optional.of("TOTP"), false)
                .orElseThrow();
        assertThat(resultado.codigo().orElseThrow().valor()).isEqualTo("AP-CU04-04");
        assertThat(resultado.exitoso()).isFalse();
    }

    @Test
    void correoNoVerificadoNoEmiteDesafio() {
        when(correos.correoVerificadoDe(dsl, usuario)).thenReturn(Optional.empty());
        assertThat(triple.verificar(
                                dsl, usuario, entrada(Optional.empty(), Optional.empty()), Optional.of("TOTP"), false)
                        .orElseThrow()
                        .exitoso())
                .isFalse();
        verifyNoInteractions(desafio);
    }
}
