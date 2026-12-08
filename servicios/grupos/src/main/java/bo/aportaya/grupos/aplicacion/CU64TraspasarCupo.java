package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.TipoDeAcuerdo;
import bo.aportaya.grupos.dominio.TraspasoAdmisible;
import bo.aportaya.grupos.infraestructura.AcuerdoRepositorio;
import bo.aportaya.grupos.infraestructura.TraspasoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-64 · Traspasar un cupo.
 *
 * <p>Dos afirmaciones que sostienen todo lo demas:
 *
 * <ul>
 *   <li><b>El turno es del cupo y el entrante lo hereda</b> (P-17.2, Pablo, 2026-12-02). La posicion en el
 *       calendario no se mueve: si se moviera, traspasar seria una forma de adelantar el propio turno y el orden por
 *       calificacion (CU-137) dejaria de significar nada. Si el grupo ya tiene turnos, el turno del cupo se republica en
 *       {@code grupos.turnos_asignados} con el titular nuevo y una version mayor, en la misma transaccion (outbox), para
 *       que {@code entregas} le pague al entrante y no al saliente.
 *   <li><b>La deuda no viaja con el cupo.</b> Las obligaciones vencidas se quedan con
 *       quien las genero; solo las futuras pasan al entrante.
 * </ul>
 */
@Service
public class CU64TraspasarCupo {

    private final Datos datos;
    private final TraspasoRepositorio traspasos;
    private final AcuerdoRepositorio acuerdos;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU64TraspasarCupo(
            Datos datos, TraspasoRepositorio traspasos, AcuerdoRepositorio acuerdos, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.traspasos = traspasos;
        this.acuerdos = acuerdos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /**
     * Si el MISMO acuerdo ya traspaso este cupo a este entrante (el reintento que {@link #ejecutar} devuelve). La API
     * lo pregunta antes de exigir la etapa del entrante: el reintento devuelve el traspaso original aunque
     * {@code transparencia} no conteste o el puntaje haya cambiado (regla 96.3.3).
     */
    @Transactional(readOnly = true)
    public boolean yaTraspasado(UUID cupoId, Optional<UUID> acuerdoId, UUID entranteId, ContextoSesion ctx) {
        if (acuerdoId.isEmpty()) return false;
        return datos.conContexto(ctx, dsl -> traspasos
                .yaTraspasado(dsl, cupoId, acuerdoId.get(), entranteId)
                .isPresent());
    }

    @Transactional
    public UUID ejecutar(EntradaTraspaso entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var cupo = traspasos
                    .estadoDelCupo(dsl, entrada.cupoId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(64, 1), "Ese cupo no existe."));

            // El cupo tiene que ser del grupo de la ruta: sin esto, el id de un cupo de otro grupo
            // pasaba con la politica del grupo de la ruta.
            if (entrada.grupoDeLaRuta().isPresent()
                    && !entrada.grupoDeLaRuta().get().equals(cupo.grupoId())) {
                throw new ErrorDeNegocio(CodigoError.de(64, 1), "Ese cupo no existe.");
            }
            // Reintento: el MISMO acuerdo ya traspaso ESTE cupo a ESTE entrante y quien llama es quien lo traspaso. Va
            // ANTES de exigir que quien llama sea el titular: despues del traspaso el titular ya es el entrante, y
            // sin esto el reintento (o el pedido que llega justo despues del commit del primero) recibia
            // AP-CU64-06 en lugar del traspaso original (regla 96.3.3, B39).
            if (entrada.acuerdoId().isPresent()) {
                var previo = traspasos.yaTraspasadoPor(
                        dsl,
                        entrada.cupoId(),
                        entrada.acuerdoId().get(),
                        entrada.entranteId(),
                        entrada.titularQueLlama());
                if (previo.isPresent()) {
                    return previo.get();
                }
            }
            // Traspasa quien tiene el cupo (decision de Pablo, 2026-10-30): el grupo ya aprobo el traspaso
            // por votacion, asi que no hace falta un organizador de intermediario. Nadie mas puede.
            if (entrada.titularQueLlama().isPresent() && !cupo.participanteId().equals(entrada.titularQueLlama())) {
                throw noEsTitular();
            }

            // Un id de acuerdo no es un acuerdo: si viene, tiene que existir, ser de este grupo,
            // ser el voto de un traspaso y haber sido APROBADO. Si no viene, vale lo que diga quien
            // llama sobre si el grupo lo exige.
            boolean acuerdoValido = entrada.acuerdoId().isEmpty()
                    ? entrada.hayAcuerdoSiSeExige()
                    : entrada.acuerdoId()
                            .flatMap(id -> acuerdos.porId(dsl, id))
                            .filter(a -> a.grupoId().equals(cupo.grupoId()))
                            .filter(a -> TipoDeAcuerdo.ADMISION_REEMPLAZO.name().equals(a.tipo()))
                            .filter(a -> "APROBADO".equals(a.estado()))
                            // El voto es sobre ESTE cupo: un acuerdo aprobado para otro cupo no autoriza este.
                            .filter(a ->
                                    a.afectado().map(entrada.cupoId()::equals).orElse(false))
                            // Y sobre ESTA persona: el grupo voto a quien entra, no un cupo libre para cualquiera.
                            .filter(a -> a.entrante()
                                    .map(entrada.entranteId()::equals)
                                    .orElse(false))
                            .isPresent();

            TraspasoAdmisible.impedimento(
                            cupo.estado(),
                            cupo.turnoCobrado(),
                            entrada.salienteAlDia(),
                            entrada.kycDelEntrante(),
                            entrada.kycMinimoDelGrupo(),
                            entrada.reputacionDelEntrante(),
                            entrada.reputacionMinimaDelGrupo(),
                            acuerdoValido)
                    .ifPresent(motivo -> {
                        throw new ErrorDeNegocio(CodigoError.de(64, motivo.numero()), motivo.mensaje());
                    });

            UUID saliente = cupo.participanteId()
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(64, 1), "Ese cupo no tiene titular."));

            // El traspaso mueve filas de OTROS participantes (el saliente, el cupo): la politica de fila deja a
            // cada titular tocar solo lo suyo. La autorizacion (permiso, acuerdo aprobado, reglas de
            // admision) ya se comprobo arriba, asi que la escritura va con rol de sistema (B8).
            Optional<UUID> traspasoNuevo = Datos.comoSistema(dsl, () -> {
                // R11H9-02 · El cupo se BLOQUEA antes de escribir y se revalida con lo que se leyo arriba. Sin esto,
                // dos traspasos del mismo cupo con DOS acuerdos distintos (cada uno bloquea solo el suyo) pasaban los
                // dos: dos filas en traspaso_cupo, un entrante ACTIVO sin cupo y dos turnos_asignados para el mismo
                // turno. Con el bloqueo, el segundo espera al primero, ve el titular nuevo y se rechaza.
                var bloqueado = traspasos
                        .bloquearCupo(dsl, entrada.cupoId())
                        .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(64, 1), "Ese cupo no existe."));
                // El mismo pedido que entro mientras el primero escribia: con el bloqueo ya ve el traspaso hecho y
                // devuelve ese, sin escribir ni publicar otra vez (regla 96.3.3).
                if (entrada.acuerdoId().isPresent()) {
                    var previo = traspasos.yaTraspasado(
                            dsl, entrada.cupoId(), entrada.acuerdoId().get(), entrada.entranteId());
                    if (previo.isPresent()) {
                        return Optional.<UUID>empty();
                    }
                }
                if (!bloqueado.participanteId().equals(Optional.of(saliente)) || entrada.acuerdoId().filter(a -> traspasos
                        .traspasadoDesdeQueSeVoto(dsl, entrada.cupoId(), a)).isPresent()) {
                    throw cupoCambioDeTitular(entrada);
                }
                if (!"OCUPADO".equals(bloqueado.estado()) || bloqueado.turnoCobrado()) {
                    var motivo = TraspasoAdmisible.Motivo.CUPO_NO_TRASPASABLE;
                    throw new ErrorDeNegocio(CodigoError.de(64, motivo.numero()), motivo.mensaje());
                }

                // El acuerdo se usa una vez, y se gasta ANTES de mover nada: el UPDATE condicionado a
                // APROBADO bloquea la fila, asi que dos pedidos simultaneos con el mismo acuerdo no
                // traspasan los dos. El segundo espera, no encuentra la fila APROBADA y se rechaza.
                if (entrada.acuerdoId().isPresent()
                        && !acuerdos.marcarEjecutado(dsl, entrada.acuerdoId().get(), ahora)) {
                    var motivo = TraspasoAdmisible.Motivo.ACUERDO_REQUERIDO;
                    throw new ErrorDeNegocio(CodigoError.de(64, motivo.numero()), motivo.mensaje());
                }

                UUID registrado = traspasos.registrar(
                        dsl,
                        entrada.cupoId(),
                        saliente,
                        entrada.entranteId(),
                        MOTIVO_CODIFICADO,
                        entrada.derechoDeCobroTransferido(),
                        entrada.acuerdoId(),
                        ahora);

                // La precondicion va en la escritura (regla 96.3.2): el cupo cambia de manos solo si sigue siendo del
                // saliente. Con el bloqueo de arriba no deberia fallar; si falla, no se escribe nada a medias.
                if (!traspasos.traspasar(
                        dsl, entrada.cupoId(), entrada.entranteId(), saliente, MOTIVO_CODIFICADO, ahora)) {
                    throw cupoCambioDeTitular(entrada);
                }

                // P-17.2: el entrante hereda el turno; se republica con su titular (lectura de filas ajenas: sistema).
                PublicacionDeTurnos.emitirDelCupo(
                        dsl,
                        outbox,
                        cupo.grupoId(),
                        entrada.cupoId(),
                        UUID.fromString(ctx.traza().id()));

                return Optional.of(registrado);
            });
            if (traspasoNuevo.isEmpty()) {
                return traspasos
                        .yaTraspasado(dsl, entrada.cupoId(), entrada.acuerdoId().orElseThrow(), entrada.entranteId())
                        .orElseThrow();
            }
            UUID traspaso = traspasoNuevo.get();

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "grupos.cupo_traspasado",
                            "traspaso_cupo",
                            traspaso,
                            Map.of(
                                    "grupoId",
                                    cupo.grupoId().toString(),
                                    "cupoId",
                                    entrada.cupoId().toString(),
                                    "motivo",
                                    entrada.motivo()),
                            UUID.fromString(ctx.traza().id())));
            return traspaso;
        });
    }

    /**
     * El cupo cambio de titular entre la lectura y el bloqueo (otro traspaso gano la carrera). Si quien llama dijo ser el
     * titular, ya no lo es: AP-CU64-06. Si no (CU-66, sin titular que comprobar), el cupo ya no se puede traspasar con
     * lo que se leyo: AP-CU64-01. Los dos codigos estan en el contrato.
     */
    private static ErrorDeNegocio cupoCambioDeTitular(EntradaTraspaso entrada) {
        if (entrada.titularQueLlama().isPresent()) {
            return noEsTitular();
        }
        var motivo = TraspasoAdmisible.Motivo.CUPO_NO_TRASPASABLE;
        return new ErrorDeNegocio(CodigoError.de(64, motivo.numero()), motivo.mensaje());
    }

    /** Quien llama no tiene el cupo: AP-CU64-06. */
    public static ErrorDeNegocio noEsTitular() {
        var motivo = TraspasoAdmisible.Motivo.NO_ES_TITULAR;
        return new ErrorDeNegocio(CodigoError.de(64, motivo.numero()), motivo.mensaje());
    }

    /**
     * La columna `traspaso_cupo.motivo` es un codigo cerrado (REEMPLAZO_POR_MORA | RETIRO | VENTA) y
     * el contrato recibe texto libre de 10 a 300 caracteres: guardar el texto violaba el CHECK y
     * respondia 500 (B21b). Este caso de uso es el traspaso/venta de un cupo, asi que el codigo es
     * VENTA; el texto libre viaja en el evento. SUPUESTO a confirmar con producto (PLAN, B21b).
     */
    static final String MOTIVO_CODIFICADO = "VENTA";

    public record EntradaTraspaso(
            UUID cupoId,
            UUID entranteId,
            String motivo,
            boolean salienteAlDia,
            String kycDelEntrante,
            String kycMinimoDelGrupo,
            int reputacionDelEntrante,
            int reputacionMinimaDelGrupo,
            boolean hayAcuerdoSiSeExige,
            boolean derechoDeCobroTransferido,
            Optional<UUID> acuerdoId,
            Optional<UUID> grupoDeLaRuta,
            Optional<UUID> titularQueLlama) {

        /** Sin grupo ni titular que comprobar: lo usan las pruebas del caso de uso y CU-66. */
        public EntradaTraspaso(
                UUID cupoId,
                UUID entranteId,
                String motivo,
                boolean salienteAlDia,
                String kycDelEntrante,
                String kycMinimoDelGrupo,
                int reputacionDelEntrante,
                int reputacionMinimaDelGrupo,
                boolean hayAcuerdoSiSeExige,
                boolean derechoDeCobroTransferido,
                Optional<UUID> acuerdoId) {
            this(
                    cupoId,
                    entranteId,
                    motivo,
                    salienteAlDia,
                    kycDelEntrante,
                    kycMinimoDelGrupo,
                    reputacionDelEntrante,
                    reputacionMinimaDelGrupo,
                    hayAcuerdoSiSeExige,
                    derechoDeCobroTransferido,
                    acuerdoId,
                    Optional.empty(),
                    Optional.empty());
        }
    }
}
