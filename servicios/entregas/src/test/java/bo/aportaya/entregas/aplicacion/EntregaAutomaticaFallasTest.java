package bo.aportaya.entregas.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.entregas.aplicacion.EntregaAutomatica.Resultado;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Condicion 181 · que falla cierra la saga (lista cerrada) y cual se reintenta. */
class EntregaAutomaticaFallasTest extends BaseDeLaDecisionDeLaSaga {

    @Test
    @DisplayName(
            "invalido: aportes o identidad no contestan al emitir, o algo inesperado: la saga sigue abierta y cuenta el intento")
    void aportesCaidoAlEmitirYRechazo() {
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "6000.00");
        elRegistroDeja("FONDEADO");
        elDesembolsoDa(DesembolsoAutomatico.Resultado.ESPERA_APORTES);
        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.ESPERA_APORTES);
        seReintenta("APORTES_O_GRUPOS_SIN_RESPUESTA");

        elDesembolsoDa(DesembolsoAutomatico.Resultado.ESPERA_IDENTIDAD);
        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.REINTENTO);
        seReintenta("IDENTIDAD_SIN_RESPUESTA");

        when(desembolso.avanzar(any(), any(), any(), any())).thenThrow(new IllegalStateException("inesperado"));
        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.REINTENTO);
        seReintenta("ERROR_INESPERADO");
    }

    @Test
    @DisplayName("invalido: aportes caido no escribe nada y la saga se reintenta")
    void aportesCaido() {
        hayAviso(turnoDe(GRUPO));

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.ESPERA_APORTES);
        verify(registro, never()).refondear(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
        seReintenta("AP-CU22-06");
    }

    @Test
    @DisplayName("invalido: un recaudo de otro grupo rechaza la saga y no fondea")
    void recaudoDeOtroGrupo() {
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(UUID.randomUUID(), "6000.00");

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.RECHAZADO);
        verify(registro, never()).refondear(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
        verify(pasos).fallar(PERIODO, "AP-CU22-07", CORRELACION);
    }

    @Test
    @DisplayName("invalido: un turno de otro grupo rechaza la saga sin preguntar a aportes")
    void turnoDeOtroGrupo() {
        hayAviso(turnoDe(UUID.randomUUID()));

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.RECHAZADO);
        assertThat(aportes.consultas).hasValue(0);
        verify(pasos).fallar(PERIODO, "TURNO_DE_OTRO_GRUPO", CORRELACION);
    }

    @Test
    @DisplayName("invalido: un metodo fuera del contrato es configuracion: no se fondea y la saga sigue abierta")
    void metodoFueraDelContrato() {
        hayAviso(turnoDe(GRUPO));
        metodoElegido = Optional.of("EFECTIVO_ORGANIZADOR");

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.REINTENTO);
        verify(registro, never()).refondear(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
        seReintenta("METODO_FUERA_DEL_CONTRATO");
    }

    @ParameterizedTest(name = "AP-CU{0}-{1}")
    @CsvSource({"28,1", "28,4", "28,12", "28,22", "22,3", "99,99"})
    @DisplayName("invalido: un codigo que no esta en la lista de definitivos, conocido o no, no cierra la saga")
    void loQueNoEsDefinitivoSeReintenta(int caso, int numero) {
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "6000.00");
        elRegistroDeja("FONDEADO");
        var codigo = CodigoError.de(caso, numero);
        when(desembolso.avanzar(any(), eq(PERIODO), any(), any())).thenThrow(new ErrorDeNegocio(codigo, "no ahora"));

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.REINTENTO);
        seReintenta(codigo.toString());
    }

    @Test
    @DisplayName("invalido: el monto ya autorizado con otro fondeo (22-17) no cambia por insistir: FALLIDA")
    void montoYaAutorizadoEsDefinitivo() {
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "6000.00");
        when(registro.refondear(any(), any(), any(), any(), eq(false)))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(22, 17), "ya autorizada"));

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.RECHAZADO);
        verify(pasos).fallar(PERIODO, "AP-CU22-17", CORRELACION);
    }
}
