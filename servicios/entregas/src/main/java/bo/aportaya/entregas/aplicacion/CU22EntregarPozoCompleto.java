package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.FondeoDelPozo;
import bo.aportaya.entregas.dominio.puertos.DeudaCubiertaPorElFondo;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.dominio.puertos.TitularDelTurno;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * CU-22 (pozo completo) · Fondear el pozo del turno con la caja confirmada.
 *
 * <p>Recibir mesa es recibir el pozo completo, y el importe no lo afirma el cliente:
 *
 * <ol>
 *   <li>{@code aportes} afirma pozo, confirmado y fondo mutual (un pendiente NO es caja);
 *   <li>se escribe en una transaccion local ({@link RegistroDelFondeo}).
 * </ol>
 *
 * <p>Si falta plata, la entrega queda BLOQUEADA con el faltante como deuda conservada, a la espera
 * de la cobertura con el fondo del grupo (ADR-055 E7, F3.L2.M05). La empresa no cubre nada: el
 * respaldo empresarial se retiro (F2.L2.M01) y este caso de uso ya no le pregunta a {@code garantia}.
 *
 * <p>Esta clase NO abre transaccion: la pregunta a {@code aportes} va fuera de ella (invariante 6).
 * Si no responde, no se escribe nada y el reintento con la misma clave es seguro.
 *
 * <p>El importe a entregar es SIEMPRE el pozo: sin deducciones sobre el principal (ambiguedad A6).
 */
@Service
public class CU22EntregarPozoCompleto {

    private final RecaudoDelPozo recaudos;
    private final RegistroDelFondeo registro;
    private final DeudaCubiertaPorElFondo deudas;
    private final TitularDelTurno titulares;

    /** Sin garantia conectada: el pozo sale entero. Lo usan las pruebas que no ejercitan la deduccion. */
    public CU22EntregarPozoCompleto(RecaudoDelPozo recaudos, RegistroDelFondeo registro, TitularDelTurno titulares) {
        this(recaudos, registro, cupo -> Optional.of(List.of()), titulares);
    }

    @Autowired
    public CU22EntregarPozoCompleto(
            RecaudoDelPozo recaudos,
            RegistroDelFondeo registro,
            DeudaCubiertaPorElFondo deudas,
            TitularDelTurno titulares) {
        this.recaudos = recaudos;
        this.registro = registro;
        this.deudas = deudas;
        this.titulares = titulares;
    }

    public record Entrada(
            UUID grupoId,
            UUID periodoId,
            UUID turnoId,
            UUID cupoId,
            UUID beneficiarioId,
            String metodoDesembolso,
            LocalDate fechaProgramada,
            String clave) {}

    /** Crea el fondeo; si ya existe lo devuelve sin escribir (R4-17). */
    public RegistroDelFondeo.Salida fondear(Entrada e, ContextoSesion ctx) {
        var recaudo = recaudo(e);
        return registro.registrar(registroDe(e, deudaDe(e)), FondeoDelPozo.calcular(recaudo), recaudo.corteEn(), ctx);
    }

    /**
     * El refondeo de la saga automatica: con un aviso nuevo de aportes, crea el fondeo o completa el que tenia
     * faltante. Es una escritura explicita, disparada por un hecho nuevo, no por repetir un pedido.
     */
    public RegistroDelFondeo.Salida fondearOCompletar(Entrada e, ContextoSesion ctx) {
        var recaudo = recaudo(e);
        return registro.refondear(
                registroDe(e, deudaDe(e)), FondeoDelPozo.calcular(recaudo), recaudo.corteEn(), ctx, false);
    }

    /**
     * {@code POST /entregas/{entregaId}/refondeo} (R4-17): una persona pide volver a medir el pozo de una entrega que
     * ya existe. Sobre una entrega autorizada o mas alla, AP-CU22-17. La pregunta a aportes va fuera de la transaccion.
     */
    /** {@code clave}: la Idempotency-Key del pedido (R10-05), obligatoria. */
    public RegistroDelFondeo.Salida refondear(UUID entregaId, String clave, ContextoSesion ctx) {
        var existente = registro.entradaDe(entregaId, ctx)
                .orElseThrow(() -> new ConsultarEntregas.EntregaNoEncontrada(entregaId));
        var recaudo = recaudo(existente);
        return registro.refondear(
                registroDe(existente, List.of()), FondeoDelPozo.calcular(recaudo), recaudo.corteEn(), ctx, clave);
    }

    /**
     * D23 · la deuda propia cubierta por el fondo, preguntada a garantia FUERA de la transaccion. Sin respuesta no se
     * fondea: entregar el pozo entero a quien le debe al fondo es perder plata de los demas (AP-CU22-06).
     */
    private List<DeudaCubiertaPorElFondo.Linea> deudaDe(Entrada e) {
        return deudas.delCupo(e.cupoId())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(22, 6),
                        "No se pudo confirmar con garantia la deuda cubierta por el fondo: no se fondea nada."));
    }

    private static RegistroDelFondeo.Entrada registroDe(Entrada e, List<DeudaCubiertaPorElFondo.Linea> deudas) {
        return new RegistroDelFondeo.Entrada(
                e.grupoId(),
                e.periodoId(),
                e.turnoId(),
                e.cupoId(),
                e.beneficiarioId(),
                e.metodoDesembolso(),
                e.fechaProgramada(),
                e.clave(),
                deudas);
    }

    /**
     * AP-CU22-26: un turno sin dueño no se entrega. Quien se retiro recupera lo que aporto; darle ademas la bolsa es pagarle
     * dos veces. La plata del periodo queda en la billetera del grupo.
     */
    private void exigirTitular(Entrada e) {
        var titular = titulares.delTurno(e.turnoId());
        if (titular.isPresent() && titular.get().participanteId().isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(22, 26),
                    "Ese turno ya no tiene dueño: la plata del periodo queda en el grupo y no se entrega a nadie.");
        }
        // Sin respuesta, o con otro dueño que la copia local todavia no conoce (un traspaso en camino): se reintenta.
        if (!titular.flatMap(TitularDelTurno.Respuesta::participanteId)
                .filter(e.beneficiarioId()::equals)
                .isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(22, 6),
                    "No se pudo confirmar con grupos quien es el dueño del turno: no se fondea nada.");
        }
    }

    private RecaudoDelPozo.Recaudo recaudo(Entrada e) {
        exigirTitular(e);
        RecaudoDelPozo.Recaudo recaudo;
        try {
            recaudo = recaudos.consultar(e.periodoId())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(22, 6), "No se pudo confirmar el recaudo con aportes: no se fondea nada."));
        } catch (RecaudoDelPozo.PeriodoSinObligaciones sinObligaciones) {
            // AP-CU22-12 (B1, EJEC10): no es AP-CU22-06. Aportes SI respondio, y reintentar no sirve.
            throw new ErrorDeNegocio(
                    CodigoError.de(22, 12),
                    "Ese periodo no tiene obligaciones de aporte: no hay pozo que fondear. Primero se generan las"
                            + " obligaciones del periodo.");
        }
        if (!e.grupoId().equals(recaudo.grupoId()) || !e.periodoId().equals(recaudo.periodoId())) {
            throw new ErrorDeNegocio(CodigoError.de(22, 7), "Ese periodo no es de ese grupo.");
        }

        return recaudo;
    }
}
