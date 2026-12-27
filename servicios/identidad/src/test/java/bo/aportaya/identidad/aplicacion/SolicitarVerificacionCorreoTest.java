package bo.aportaya.identidad.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.infraestructura.GeneradorDeCodigoDeCorreo;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * R-B-07 y R-B-12 (REV-B): con el codigo fijo de TEST no se manda el correo; con el aleatorio, si. Sin base: el
 * repositorio y el correo son dobles (regla 65).
 */
class SolicitarVerificacionCorreoTest {

    private static final Instant AHORA = Instant.parse("2026-12-04T12:00:00Z");
    private static final String CORREO = "persona.sintetica@example.invalid";

    private final VerificacionCorreoRepositorio repositorio = mock(VerificacionCorreoRepositorio.class);
    private final CorreoDeVerificacion correo = mock(CorreoDeVerificacion.class);
    private final TransactionTemplate transaccion = mock(TransactionTemplate.class);
    private final Reloj reloj = () -> AHORA;

    @SuppressWarnings("unchecked")
    private SolicitarVerificacionCorreo armar(GeneradorDeCodigoDeCorreo codigos) {
        when(transaccion.execute(any()))
                .thenAnswer(inv -> ((TransactionCallback<Object>) inv.getArgument(0)).doInTransaction(null));
        when(repositorio.correoConCuentaActiva(anyString(), any())).thenReturn(false);
        var salida = new VerificacionCorreoRepositorio.Solicitada(
                UUID.randomUUID(),
                "pe***@example.invalid",
                OffsetDateTime.ofInstant(AHORA, ZoneOffset.UTC).plusMinutes(10));
        when(repositorio.preparar(anyString(), any(), anyString(), anyString(), any(), any()))
                .thenReturn(new VerificacionCorreoRepositorio.Preparada(salida, codigos.nuevo(), true, null));
        return new SolicitarVerificacionCorreo(
                repositorio,
                correo,
                reloj,
                transaccion,
                codigos,
                mock(AvisarAlDuenioDelCorreo.class),
                new bo.aportaya.identidad.CupoLibre(),
                0L);
    }

    private static ContextoSesion contexto() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("correcto: con el codigo aleatorio el correo se manda")
    void conAleatorioSeManda() {
        GeneradorDeCodigoDeCorreo aleatorio = () -> "135790";
        armar(aleatorio).ejecutar(CORREO, UUID.randomUUID(), "127.0.0.1", "prueba", contexto());

        verify(correo).enviarCodigo(eq(CORREO), eq("135790"), any(Duration.class));
    }

    @Test
    @DisplayName("limite: con el codigo fijo de TEST no se manda ningun correo y la solicitud igual responde")
    void conFijoNoSeManda() {
        GeneradorDeCodigoDeCorreo fijo = new GeneradorDeCodigoDeCorreo() {
            @Override
            public String nuevo() {
                return "246810";
            }

            @Override
            public boolean seEnviaPorCorreo() {
                return false;
            }
        };
        var r = armar(fijo).ejecutar(CORREO, UUID.randomUUID(), "127.0.0.1", "prueba", contexto());

        verify(correo, never()).enviarCodigo(anyString(), anyString(), any());
        assertThat(r.destinoEnmascarado()).isEqualTo("pe***@example.invalid");
    }
}
