package bo.aportaya.identidad.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** L2 · rotating the TOTP: cooldown first, then the current factor, then the inline step-up code. */
class RotarTotpTest {

    private static final UUID TITULAR = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final Instant AHORA = Instant.parse("2026-12-12T15:00:00Z");
    private static final Duration ENFRIAMIENTO = Duration.ofHours(24);

    private final FactorTotpRepositorio factores = mock(FactorTotpRepositorio.class);
    private final AccesoRepositorio accesos = mock(AccesoRepositorio.class);
    private final IntentosDeRotacionTotp intentos = mock(IntentosDeRotacionTotp.class);
    private final EnrolarTotp enrolar = mock(EnrolarTotp.class);
    private RotarTotp rotar;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void armar() {
        var datos = mock(Datos.class);
        when(datos.conContexto(any(), any()))
                .thenAnswer(i -> ((Function<Object, Object>) i.getArgument(1)).apply(null));
        Reloj reloj = () -> AHORA;
        rotar = new RotarTotp(datos, factores, accesos, intentos, enrolar, reloj, ENFRIAMIENTO);
        when(factores.tieneTotpConfirmado(any(), eq(TITULAR))).thenReturn(true);
    }

    private static ContextoSesion ctx() {
        return ContextoSesion.de(
                TITULAR, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("correcto: con un código vigente del TOTP actual se genera un pendiente nuevo del titular del token")
    void rotaConCodigoVigente() {
        var inicio = new EnrolarTotp.Inicio(UUID.randomUUID(), "SEMILLASINTETICA", "otpauth://totp/x");
        when(enrolar.nuevoPendiente(any(), eq(TITULAR))).thenReturn(inicio);

        assertThat(rotar.iniciar("287082", ctx())).isSameAs(inicio);
    }

    @Test
    @DisplayName("límite: el enfriamiento se mide desde ahora menos el plazo configurado (ADR-038 §5)")
    void enfriamientoDesdeElPlazo() {
        rotar.iniciar("287082", ctx());

        var desde = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(accesos).factorReinscritoDesde(any(), eq(TITULAR), desde.capture());
        assertThat(desde.getValue()).isEqualTo(AHORA.atOffset(ZoneOffset.UTC).minus(ENFRIAMIENTO));
    }

    @Test
    @DisplayName("inválido: dentro del enfriamiento de una reinscripción asistida, AP-CU04-11 y el código ni se mira")
    void rechazaEnEnfriamiento() {
        when(accesos.factorReinscritoDesde(any(), eq(TITULAR), any())).thenReturn(true);

        assertThatThrownBy(() -> rotar.iniciar("287082", ctx()))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-11");
        verify(intentos, never())
                .exigir(anyString(), any(), anyString(), anyString(), org.mockito.ArgumentMatchers.anyBoolean());
        verify(enrolar, never()).nuevoPendiente(any(), any());
    }

    @Test
    @DisplayName("inválido: sin TOTP confirmado no hay nada que rotar, AP-CU04-06")
    void rechazaSinFactor() {
        when(factores.tieneTotpConfirmado(any(), eq(TITULAR))).thenReturn(false);

        assertThatThrownBy(() -> rotar.iniciar("287082", ctx()))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-06");
        verify(enrolar, never()).nuevoPendiente(any(), any());
    }

    @Test
    @DisplayName("inválido: un código que no es del TOTP actual (o ya usado), AP-CU04-04 y no se crea pendiente")
    void rechazaCodigoMalo() {
        doThrow(new ErrorDeNegocio(bo.aportaya.plataforma.dominio.CodigoError.de(4, 4), "Código rechazado"))
                .when(intentos)
                .exigir(eq("000000"), any(), anyString(), anyString(), org.mockito.ArgumentMatchers.anyBoolean());

        assertThatThrownBy(() -> rotar.iniciar("000000", ctx()))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-04");
        verify(enrolar, never()).nuevoPendiente(any(), any());
    }
}
