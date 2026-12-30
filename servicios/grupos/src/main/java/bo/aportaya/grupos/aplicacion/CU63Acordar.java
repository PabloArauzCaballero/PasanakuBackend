package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.ComputoDeVotacion;
import bo.aportaya.grupos.dominio.ComputoDeVotacion.Sentido;
import bo.aportaya.grupos.dominio.ResumenDeAcuerdo;
import bo.aportaya.grupos.dominio.TipoDeAcuerdo;
import bo.aportaya.grupos.infraestructura.AcuerdoRepositorio;
import bo.aportaya.grupos.infraestructura.AcuerdoRepositorio.ComputoResumen;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-63 · Proponer y votar un acuerdo.
 *
 * <p>Ningun efecto colectivo se ejecuta sin acuerdo aprobado, y el efecto va en la
 * MISMA transaccion que la aprobacion: si el efecto falla, el acuerdo no queda
 * aprobado sin su efecto — que seria un grupo convencido de que decidio algo que no
 * ocurrio.
 */
@Service
public class CU63Acordar {

    private final Datos datos;
    private final AcuerdoRepositorio acuerdos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final InterruptoresDeGrupos interruptores;

    public CU63Acordar(
            Datos datos, AcuerdoRepositorio acuerdos, Outbox outbox, Reloj reloj, InterruptoresDeGrupos interruptores) {
        this.datos = datos;
        this.acuerdos = acuerdos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.interruptores = interruptores;
    }

    @Transactional
    public UUID proponer(EntradaPropuesta entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        TipoDeAcuerdo tipo = TipoDeAcuerdo.deContrato(entrada.tipo());
        interruptores.exigir(tipo);

        return datos.conContexto(ctx, dsl -> {
            // No se vota dos veces lo mismo en paralelo: dos votaciones abiertas
            // sobre el mismo objeto pueden aprobar cosas contradictorias.
            if (acuerdos.hayAcuerdoAbierto(dsl, entrada.grupoId(), tipo.name(), entrada.afectado())) {
                throw yaHayUna();
            }

            // Dos propuestas a la vez pasan las dos esa lectura: la que decide es la base.
            UUID acuerdoId = acuerdos.proponer(
                            dsl,
                            entrada.grupoId(),
                            tipo.name(),
                            entrada.descripcion(),
                            entrada.propuestoPor(),
                            entrada.quorumRequerido(),
                            entrada.afectado(),
                            entrada.entrante(),
                            ahora,
                            entrada.cierraEn())
                    .orElseThrow(CU63Acordar::yaHayUna);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "grupos.acuerdo_propuesto",
                            "acuerdo",
                            acuerdoId,
                            Map.of("grupoId", entrada.grupoId().toString(), "tipo", tipo.name()),
                            UUID.fromString(ctx.traza().id())));
            return acuerdoId;
        });
    }

    @Transactional
    public Sentido votar(UUID acuerdoId, UUID participanteId, String sentidoPedido, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            acuerdos.tomar(dsl, acuerdoId);
            var acuerdo = acuerdos.porId(dsl, acuerdoId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(63, 1), "Ese acuerdo no existe."));

            interruptores.exigir(TipoDeAcuerdo.valueOf(acuerdo.tipo()));

            if (!"ABIERTO".equals(acuerdo.estado()) || ahora.isAfter(acuerdo.cierraEn())) {
                throw new ErrorDeNegocio(CodigoError.de(63, 4), "La votacion ya esta cerrada.");
            }

            // Los dos tipos que quedan (reemplazo y disolucion) no tienen parte interesada que deba abstenerse:
            // todo participante vota con el peso de sus cupos.
            Sentido sentido = Sentido.valueOf(sentidoPedido);
            BigDecimal peso = acuerdos.pesoDe(dsl, participanteId);

            acuerdos.votar(dsl, acuerdoId, participanteId, sentido.name(), peso, ahora);
            return sentido;
        });
    }

    /** Al alcanzarse el quorum o vencer el plazo: computa, resuelve y emite. */
    @Transactional
    public String resolver(UUID acuerdoId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var acuerdo = acuerdos.porId(dsl, acuerdoId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(63, 1), "Ese acuerdo no existe."));
            if (!"ABIERTO".equals(acuerdo.estado())) {
                // Ya resuelto: se contesta lo que quedo, sin recomputar ni volver a emitir (idempotente).
                return acuerdo.estado();
            }

            ComputoDeVotacion computo = ComputoDeVotacion.de(
                    acuerdos.votosDe(dsl, acuerdoId), acuerdos.pesoTotalDelGrupo(dsl, acuerdo.grupoId()));

            // Sin quorum al vencer el plazo el acuerdo EXPIRA: no se ejecuta nada, y
            // el modelo no tiene un estado «rechazado por quorum» que inventar.
            String estado;
            if (computo.alcanza(acuerdo.quorum())) {
                estado = "APROBADO";
            } else if (ahora.isAfter(acuerdo.cierraEn())) {
                estado = "EXPIRADO";
            } else if (computo.puedeAlcanzar(acuerdo.quorum())) {
                // Faltan votos que todavia pueden alcanzar el quorum: la votacion sigue abierta. Resolverla al
                // primer voto la cerraba RECHAZADA y los demas ya no podian votar (B38).
                return "EN_VOTACION";
            } else {
                // Ni con todo el peso que falta a favor se alcanza el quorum: no hay nada que esperar.
                estado = "RECHAZADO";
            }

            if (!acuerdos.resolver(dsl, acuerdoId, estado, resumen(computo), ahora)) {
                // Otro voto lo resolvio entre la lectura y la escritura: un solo `acuerdo_resuelto` (F1.L3.M07).
                return acuerdos.porId(dsl, acuerdoId).map(a -> a.estado()).orElse(estado);
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "grupos.acuerdo_resuelto",
                            "acuerdo",
                            acuerdoId,
                            Map.of(
                                    "grupoId",
                                    acuerdo.grupoId().toString(),
                                    "estado",
                                    estado,
                                    "tipo",
                                    TipoDeAcuerdo.valueOf(acuerdo.tipo()).aContrato()),
                            UUID.fromString(ctx.traza().id())));
            return estado;
        });
    }

    /**
     * Cancela una votacion abierta; anda tambien con los interruptores apagados. Solo quien la propuso y mientras nadie
     * voto: con un voto, la decision ya es del grupo y sigue hasta terminar o vencer (condicion 195). Quien administra
     * el grupo no baja una ajena. Repetirlo devuelve lo mismo sin volver a emitir.
     */
    @Transactional
    public String cancelar(UUID acuerdoId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            acuerdos.tomar(dsl, acuerdoId);
            var acuerdo = acuerdos.porId(dsl, acuerdoId)
                    .filter(a -> acuerdos.loPropuso(dsl, acuerdoId, ctx.usuarioId()))
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(63, 1), "Ese acuerdo no existe."));
            if (AcuerdoRepositorio.CANCELADO.equals(acuerdo.estado())) {
                return AcuerdoRepositorio.CANCELADO;
            }
            if ("ABIERTO".equals(acuerdo.estado()) && acuerdos.tieneVotos(dsl, acuerdoId)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(63, 10), "Ya hay al menos un voto: la votación sigue hasta terminar o vencer.");
            }
            if (!acuerdos.cancelar(dsl, acuerdoId, ahora)) {
                throw new ErrorDeNegocio(CodigoError.de(63, 8), "Esa votación ya terminó: no se puede cancelar.");
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "grupos.acuerdo_resuelto",
                            "acuerdo",
                            acuerdoId,
                            Map.of(
                                    "grupoId",
                                    acuerdo.grupoId().toString(),
                                    "estado",
                                    AcuerdoRepositorio.CANCELADO,
                                    "tipo",
                                    TipoDeAcuerdo.valueOf(acuerdo.tipo()).aContrato()),
                            UUID.fromString(ctx.traza().id())));
            return AcuerdoRepositorio.CANCELADO;
        });
    }

    /** Los acuerdos del grupo, filtrados: para que quien pidio un traspaso encuentre su votacion. */
    @Transactional(readOnly = true)
    public List<ResumenDeAcuerdo> delGrupo(
            UUID grupoId,
            Optional<String> tipoDelContrato,
            Optional<String> estado,
            Optional<UUID> afectado,
            ContextoSesion ctx) {
        Optional<String> tipo =
                tipoDelContrato.map(t -> TipoDeAcuerdo.deContrato(t).name());
        // Quien entra es OTRO participante, y la politica de fila deja ver solo la propia: la lectura va
        // con rol de sistema. Quien llama ya se comprobo que participa del grupo (AcuerdosController).
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(
                        dsl, () -> acuerdos.delGrupo(dsl, grupoId, tipo, estado, afectado, ctx.usuarioId())));
    }

    private static ErrorDeNegocio yaHayUna() {
        return new ErrorDeNegocio(CodigoError.de(63, 2), "Ya hay una votacion abierta sobre lo mismo.");
    }

    private ComputoResumen resumen(ComputoDeVotacion computo) {
        return new ComputoResumen(
                computo.aFavor().shortValue(),
                computo.enContra().shortValue(),
                computo.abstenciones().shortValue());
    }

    public record EntradaPropuesta(
            UUID grupoId,
            String tipo,
            String descripcion,
            UUID propuestoPor,
            BigDecimal quorumRequerido,
            Optional<UUID> afectado,
            OffsetDateTime cierraEn,
            Optional<UUID> entrante) {

        /** Sin persona entrante: todo acuerdo que no es un traspaso. */
        public EntradaPropuesta(
                UUID grupoId,
                String tipo,
                String descripcion,
                UUID propuestoPor,
                BigDecimal quorumRequerido,
                Optional<UUID> afectado,
                OffsetDateTime cierraEn) {
            this(grupoId, tipo, descripcion, propuestoPor, quorumRequerido, afectado, cierraEn, Optional.empty());
        }
    }
}
