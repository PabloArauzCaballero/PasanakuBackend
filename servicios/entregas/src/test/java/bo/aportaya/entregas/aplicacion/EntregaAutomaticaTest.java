package bo.aportaya.entregas.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.entregas.aplicacion.EntregaAutomatica.PeriodoRecaudado;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica.Resultado;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * F3.L2.M01 + H3.S2.M1 · la DECISION de la saga contra DOBLES (regla 65), en sus tres niveles: aportes es un doble del
 * puerto {@link RecaudoDelPozo}; el registro, los pasos locales y el desembolso son mocks. La persistencia real esta en
 * {@code CU133EntregaAutomaticaTest} y {@code CU133DesembolsoAutomatico*Test}.
 */
class EntregaAutomaticaTest extends BaseDeLaDecisionDeLaSaga {

    @Test
    @DisplayName(
            "correcto: con el turno conocido y el pozo en caja, fondea con la clave del periodo y sigue con la orden")
    void fondeaYCierra() {
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "6000.00");
        elRegistroDeja("FONDEADO");
        elDesembolsoDa(DesembolsoAutomatico.Resultado.ORDENADA);

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.ORDENADA);

        var pedido = ArgumentCaptor.forClass(RegistroDelFondeo.Entrada.class);
        // R4-17: la saga usa el refondeo explicito de sistema (no el de una persona), no la creacion.
        verify(registro).refondear(pedido.capture(), any(), any(), any(), org.mockito.ArgumentMatchers.eq(false));
        assertThat(pedido.getValue().clave()).isEqualTo("fondeo-auto-" + PERIODO);
        assertThat(pedido.getValue().turnoId()).isEqualTo(TURNO);
        assertThat(pedido.getValue().metodoDesembolso()).isEqualTo("BILLETERA_MOVIL");
        assertThat(pedido.getValue().fechaProgramada()).isEqualTo(RELOJ.hoy());
        verify(pasos).cerrar(PERIODO, "COMPLETADA", 4, CORRELACION);
    }

    @Test
    @DisplayName("limite: fondeada pero la orden espera (cuenta no apta, medida, proveedor): la saga sigue abierta")
    void ordenEsperaYElBarridoLaRetoma() {
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "6000.00");
        elRegistroDeja("FONDEADO");
        for (var espera : List.of(
                DesembolsoAutomatico.Resultado.ESPERA_DESTINO,
                DesembolsoAutomatico.Resultado.ESPERA_PROVEEDOR,
                DesembolsoAutomatico.Resultado.ESPERA_MEDIDA,
                DesembolsoAutomatico.Resultado.ESPERA_VALIDACION)) {
            elDesembolsoDa(espera);
            assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.ESPERA_DESTINO);
        }
        verify(pasos, org.mockito.Mockito.times(4)).postergar(PERIODO, CORRELACION);
        verify(pasos, never()).cerrar(any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("invalido: el recaudo dejo de estar completo: no avanza (EN_CURSO) y un aviso nuevo la reabre")
    void sinRecaudoNoAvanza() {
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "6000.00");
        elRegistroDeja("FONDEADO");
        elDesembolsoDa(DesembolsoAutomatico.Resultado.SIN_RECAUDO);

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.SIN_RECAUDO);
        verify(pasos).cerrar(PERIODO, "EN_CURSO", 3, CORRELACION);
    }

    @Test
    @DisplayName("correcto: el aviso nuevo se registra y fondea en el mismo paso")
    void avisoNuevoFondea() {
        var aviso = new PeriodoRecaudado(UUID.randomUUID(), UUID.randomUUID(), PERIODO, GRUPO, "COMPLETO");
        when(pasos.avisar(aviso.eventoId(), aviso.correlationId(), PERIODO, GRUPO, "COMPLETO"))
                .thenReturn(true);
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "6000.00");
        elRegistroDeja("FONDEADO");
        elDesembolsoDa(DesembolsoAutomatico.Resultado.ORDENADA);

        assertThat(automatica.recibir(aviso)).isEqualTo(Resultado.ORDENADA);
    }

    @Test
    @DisplayName("limite: el mismo aviso dos veces no vuelve a preguntar ni a fondear")
    void avisoDuplicado() {
        var aviso = new PeriodoRecaudado(UUID.randomUUID(), UUID.randomUUID(), PERIODO, GRUPO, "COMPLETO");
        when(pasos.avisar(any(), any(), any(), any(), any())).thenReturn(false);

        assertThat(automatica.recibir(aviso)).isEqualTo(Resultado.DUPLICADO);
        assertThat(aportes.consultas).hasValue(0);
        verify(registro, never()).refondear(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    @DisplayName("limite: el aviso antes que los turnos deja la saga esperando, sin preguntar a aportes")
    void turnoTodaviaDesconocido() {
        hayAviso(Optional.empty());

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.ESPERA_TURNO);
        assertThat(aportes.consultas).hasValue(0);
        seReintenta("TURNO_DESCONOCIDO");
    }

    @Test
    @DisplayName("limite: con faltante la saga queda EN_CURSO, esperando otro aviso del mismo periodo")
    void conFaltante() {
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "5000.00");
        elRegistroDeja("CON_PENDIENTE");

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.CON_PENDIENTE);
        verify(pasos).cerrar(PERIODO, "EN_CURSO", 1, CORRELACION);
    }

    @Test
    @DisplayName("limite: una saga que ya no esta INICIADA no hace nada")
    void sinPendiente() {
        when(pasos.pendiente(PERIODO)).thenReturn(Optional.empty());

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.SIN_PENDIENTE);
        assertThat(aportes.consultas).hasValue(0);
    }

    @Test
    @DisplayName("limite: sin cuenta verificada todavia no hay metodo: la saga espera y no se fondea")
    void sinMetodoEspera() {
        hayAviso(turnoDe(GRUPO));
        metodoElegido = Optional.empty();

        assertThat(automatica.avanzar(PERIODO)).isEqualTo(Resultado.ESPERA_METODO);
        assertThat(aportes.consultas).hasValue(0);
        verify(pasos).postergar(PERIODO, CORRELACION);
        verify(pasos, never()).cerrar(any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("limite: el barrido sigue con las demas sagas aunque una falle")
    void barridoSigueTrasUnFallo() {
        UUID roto = UUID.randomUUID();
        var ahora = RELOJ.ahora().atOffset(ZoneOffset.UTC);
        when(pasos.iniciadas(ahora.minus(Duration.ofMinutes(5)), ahora, 10)).thenReturn(List.of(roto, PERIODO));
        when(pasos.pendiente(roto)).thenThrow(new IllegalStateException("base caida"));
        hayAviso(turnoDe(GRUPO));
        aportesConfirma(GRUPO, "6000.00");
        elRegistroDeja("FONDEADO");
        elDesembolsoDa(DesembolsoAutomatico.Resultado.ORDENADA);

        assertThat(automatica.barrer(Duration.ofMinutes(5), 10)).isEqualTo(1);
    }
}
