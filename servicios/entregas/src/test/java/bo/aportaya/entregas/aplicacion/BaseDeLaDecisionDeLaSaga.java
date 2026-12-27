package bo.aportaya.entregas.aplicacion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.entregas.aplicacion.PasosDeEntregaAutomatica.Pendiente;
import bo.aportaya.entregas.dominio.FondeoDelPozo;
import bo.aportaya.entregas.dominio.puertos.MetodoDeDesembolso;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.dominio.puertos.TitularDelTurno;
import bo.aportaya.entregas.dominio.puertos.TitularDelTurno.Respuesta;
import bo.aportaya.entregas.infraestructura.SagaDeEntregaAutomaticaRepositorio.Saga;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio.Turno;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Los dobles de {@link EntregaAutomaticaTest} y {@link EntregaAutomaticaFallasTest} (regla 65). */
abstract class BaseDeLaDecisionDeLaSaga {

    protected static final UUID TITULAR = UUID.randomUUID();

    protected static final TitularDelTurno CON_DUENO = turno -> Optional.of(new Respuesta(Optional.of(TITULAR)));

    protected static final UUID GRUPO = UUID.randomUUID();
    protected static final UUID PERIODO = UUID.randomUUID();
    protected static final UUID TURNO = UUID.randomUUID();
    protected static final String CORRELACION = UUID.randomUUID().toString();
    protected static final Reloj RELOJ = Reloj.fijo(Instant.parse("2026-11-21T15:00:00Z"));

    /** DOBLE de aportes: responde lo cargado; vacio = caido. */
    static final class Aportes implements RecaudoDelPozo {
        Optional<Recaudo> respuesta = Optional.empty();
        final AtomicInteger consultas = new AtomicInteger();

        @Override
        public Optional<Recaudo> consultar(UUID periodoId) {
            consultas.incrementAndGet();
            return respuesta;
        }
    }

    /** DOBLE del puerto {@link MetodoDeDesembolso} con la PROPUESTA del diseño (DECISION_REQUIRED). */
    protected Optional<String> metodoElegido = Optional.of("BILLETERA_MOVIL");

    protected final MetodoDeDesembolso metodo = beneficiario -> metodoElegido;
    protected final PasosDeEntregaAutomatica pasos = mock(PasosDeEntregaAutomatica.class);
    protected final RegistroDelFondeo registro = mock(RegistroDelFondeo.class);
    protected final Aportes aportes = new Aportes();
    /** DOBLE del paso que sigue al fondeo (se prueba en CU133DesembolsoAutomatico*Test). */
    protected final DesembolsoAutomatico desembolso = mock(DesembolsoAutomatico.class);

    protected final EntregaAutomatica automatica = new EntregaAutomatica(
            pasos, new CU22EntregarPozoCompleto(aportes, registro, CON_DUENO), RELOJ, metodo, desembolso);

    protected void elDesembolsoDa(DesembolsoAutomatico.Resultado resultado) {
        when(desembolso.avanzar(any(), eq(PERIODO), eq("BILLETERA_MOVIL"), eq(CORRELACION)))
                .thenReturn(resultado);
    }

    protected static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    protected void hayAviso(Optional<Turno> turno) {
        when(pasos.pendiente(PERIODO))
                .thenReturn(Optional.of(new Pendiente(new Saga(PERIODO, GRUPO, "INICIADA", CORRELACION, 0), turno)));
    }

    protected static Optional<Turno> turnoDe(UUID grupo) {
        return Optional.of(new Turno(TURNO, grupo, PERIODO, UUID.randomUUID(), TITULAR, 1));
    }

    protected void aportesConfirma(UUID grupo, String confirmado) {
        aportes.respuesta = Optional.of(new RecaudoDelPozo.Recaudo(
                PERIODO, grupo, OffsetDateTime.now(), bob("6000.00"), bob(confirmado), bob("0.00")));
    }

    protected void elRegistroDeja(String estado) {
        var cifras = new FondeoDelPozo.Resultado(bob("6000.00"), bob("6000.00"), bob("0.00"), bob("0.00"), bob("0.00"));
        when(registro.refondear(any(), any(), any(), any(), org.mockito.ArgumentMatchers.eq(false)))
                .thenReturn(new RegistroDelFondeo.Salida(UUID.randomUUID(), UUID.randomUUID(), estado, cifras, true));
    }

    protected void seReintenta(String motivo) {
        verify(pasos)
                .reintentar(
                        argThat(s -> PERIODO.equals(s.periodoId())),
                        eq(motivo),
                        eq(RELOJ.ahora().atOffset(ZoneOffset.UTC)));
        verify(pasos, never()).cerrar(any(), any(), anyInt(), any());
        verify(pasos, never()).fallar(any(), any(), any());
    }
}
