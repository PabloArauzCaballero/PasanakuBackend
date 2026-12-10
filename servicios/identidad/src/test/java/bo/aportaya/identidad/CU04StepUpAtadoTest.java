package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * CU-04 · step-up v2 (EJEC-13, contrato step-up-jwt.md §v2): el criterio de la boveda sobre la atadura incoherente. La
 * matriz completa vive en {@code StepUpV2Test} y en la prueba de contrato {@code StepUpV2ContratoConsumidoresTest}.
 */
@Timeout(60) // primer Mockito en una maquina cargada
class CU04StepUpAtadoTest {

    @Test
    @DisplayName("Dado un operador con factor enrolado · Cuando abre un step-up ADMIN atado a AUTORIZAR_ENTREGA para"
            + " aportaya-nucleo-financiero · Entonces se rechaza con AP-CU04-12 y no se abre desafío")
    void actoDeOtraAudiencia() {
        UUID operador = UUID.randomUUID();
        var factor = mock(DesafioDeFactor.class);
        var accesos = mock(AccesoRepositorio.class);
        when(accesos.factorActivo(any(), eq(operador))).thenReturn(Optional.of("TOTP"));
        var stepUp = new CU04StepUp(
                mock(Datos.class),
                accesos,
                factor,
                mock(EmisorDeAcceso.class),
                org.mockito.Mockito.mock(bo.aportaya.plataforma.mensajeria.Outbox.class),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24),
                new DesafiosEnMemoria(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                org.mockito.Mockito.mock(bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio.class));
        var ctx = ContextoSesion.de(
                operador, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));

        // El mismo camino que el controlador: la atadura se valida antes de llegar al caso de uso.
        assertThatThrownBy(() -> stepUp.abrir(
                        "ADMIN",
                        AtaduraDeEvidencia.de(
                                "ADMIN",
                                "aportaya-nucleo-financiero",
                                "AUTORIZAR_ENTREGA",
                                UUID.randomUUID().toString(),
                                "1500.00",
                                "BOB"),
                        ctx))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo())
                .isEqualTo(AtaduraDeEvidencia.ATADURA_INVALIDA);
        verifyNoInteractions(factor);
    }
}
