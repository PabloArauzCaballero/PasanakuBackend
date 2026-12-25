package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.dominio.puertos.TitularDelTurno;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.support.TransactionOperations;

/**
 * CU-28 · EJEC-20b (R20-01): la relectura del recaudo del periodo a su dueño, {@code aportes}, justo antes de emitir
 * (reglas 98.4.2 y 91.3). Dos pasos: una lectura corta del periodo de la entrega en su propia transaccion, y la
 * consulta remota FUERA de toda transaccion (invariante 6). Lo que devuelve es la precondicion que
 * {@link CondicionesDeEmision} exige al escribir. Vacio = no se pudo confirmar (o es un reintento idempotente, que no
 * vuelve a preguntar: la escritura devuelve la orden que ya existe antes de mirar el recaudo).
 */
final class RecaudoAntesDeEmitir {

    /**
     * Lo que afirman HOY los dueños de cada dato: cuanto se recaudo ({@code aportes}) y si el turno sigue teniendo dueño
     * ({@code grupos}). Vacio = no se pudo confirmar. {@code titularEsperado}: a quien nombra la copia local del turno.
     */
    record Afirmado(
            Optional<RecaudoDelPozo.Recaudo> recaudo,
            Optional<TitularDelTurno.Respuesta> titular,
            Optional<UUID> titularEsperado) {
        static final Afirmado NADA = new Afirmado(Optional.empty(), Optional.empty(), Optional.empty());
    }

    private record Preguntar(UUID periodoId, UUID turnoId, Optional<UUID> titularEsperado) {}

    private final Datos datos;
    private final DesembolsoRepositorio desembolsos;
    private final EntregaRepositorio entregas;
    private final RecaudoDelPozo recaudos;
    private final TitularDelTurno titulares;
    private final TurnoDelGrupoRepositorio turnos = new TurnoDelGrupoRepositorio();
    private final TransactionOperations transaccion;

    RecaudoAntesDeEmitir(
            Datos datos,
            DesembolsoRepositorio desembolsos,
            EntregaRepositorio entregas,
            RecaudoDelPozo recaudos,
            TitularDelTurno titulares,
            TransactionOperations transaccion) {
        this.datos = datos;
        this.desembolsos = desembolsos;
        this.entregas = entregas;
        this.recaudos = recaudos;
        this.titulares = titulares;
        this.transaccion = transaccion;
    }

    Afirmado leer(CU28EmitirDesembolso.EntradaOrden entrada, ContextoSesion ctx) {
        Optional<Preguntar> pregunta = transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            if (desembolsos
                    .porClave(dsl, entrada.entregaId(), entrada.claveIdempotencia())
                    .isPresent()) {
                return Optional.<Preguntar>empty();
            }
            return entregas.ver(dsl, entrada.entregaId())
                    .map(e -> new Preguntar(
                            e.periodoId(),
                            e.turnoId(),
                            turnos.delPeriodo(dsl, e.periodoId())
                                    .filter(copia -> copia.turnoId().equals(e.turnoId()))
                                    .map(TurnoDelGrupoRepositorio.Turno::titularParticipanteId)));
        }));
        return pregunta.map(p -> new Afirmado(
                        recaudos.consultar(p.periodoId()), titulares.delTurno(p.turnoId()), p.titularEsperado()))
                .orElse(Afirmado.NADA);
    }
}
