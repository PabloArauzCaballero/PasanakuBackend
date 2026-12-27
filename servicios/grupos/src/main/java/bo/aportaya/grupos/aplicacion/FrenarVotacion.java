package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.TipoDeAcuerdo;
import bo.aportaya.grupos.dominio.VotacionParaFrenar;
import bo.aportaya.grupos.dominio.VotacionParaFrenar.Freno;
import bo.aportaya.grupos.infraestructura.AcuerdoRepositorio;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.FrenoDeVotacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-63 · Soporte o Riesgos frenan una votacion por abuso (condicion 195). Es la unica forma de parar una que ya tiene votos.
 *
 * <p>Corre con contexto de sistema: quien opera no es del grupo y la politica de fila no lo conoce. La puerta es el permiso
 * del controlador ({@code VOTACION_FRENAR}).
 */
@Service
public class FrenarVotacion {

    private final Datos datos;
    private final AcuerdoRepositorio acuerdos;
    private final FrenoDeVotacionRepositorio frenos;
    private final CalendarioDelGrupoRepositorio grupos;
    private final Outbox outbox;
    private final Reloj reloj;

    public FrenarVotacion(
            Datos datos,
            AcuerdoRepositorio acuerdos,
            FrenoDeVotacionRepositorio frenos,
            CalendarioDelGrupoRepositorio grupos,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.acuerdos = acuerdos;
        this.frenos = frenos;
        this.grupos = grupos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<VotacionParaFrenar> buscar(String texto, boolean soloAbiertas, ContextoSesion ctx) {
        return datos.conContexto(sistema(ctx), dsl -> frenos.buscar(dsl, texto.strip(), soloAbiertas));
    }

    /**
     * La votacion queda {@code CANCELADA}, la constancia guardada y el grupo avisado, todo o nada. Toma la fila antes de mirar,
     * igual que votar: un voto que llega a la vez no la resuelve por detras. Repetirlo devuelve el primer freno.
     */
    @Transactional
    public Freno frenar(UUID acuerdoId, String motivo, ContextoSesion ctx) {
        return datos.conContexto(sistema(ctx), dsl -> {
            acuerdos.tomar(dsl, acuerdoId);
            var acuerdo = acuerdos.porId(dsl, acuerdoId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(63, 1), "Esa votación no existe."));
            var anterior = frenos.frenoDe(dsl, acuerdoId);
            if (anterior.isPresent()) {
                return anterior.get();
            }
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            if (!acuerdos.cancelar(dsl, acuerdoId, ahora)) {
                throw new ErrorDeNegocio(CodigoError.de(63, 11), "Esa votación ya terminó: no se puede frenar.");
            }
            var freno = new Freno(motivo.strip(), ctx.usuarioId(), ahora);
            frenos.registrar(dsl, acuerdoId, freno);

            String tipo = TipoDeAcuerdo.valueOf(acuerdo.tipo()).aContrato();
            UUID correlacion = UUID.fromString(ctx.traza().id());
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
                                    tipo),
                            correlacion));
            // Sin el motivo ni quien la freno o la propuso: el evento lo leen otros servicios y termina en un aviso al
            // grupo.
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "grupos.votacion_frenada",
                            "acuerdo",
                            acuerdoId,
                            Map.of(
                                    "grupoId",
                                    acuerdo.grupoId().toString(),
                                    "grupoNombre",
                                    frenos.nombreDelGrupo(dsl, acuerdo.grupoId()),
                                    "tipo",
                                    tipo,
                                    "usuarioIds",
                                    grupos.usuariosVinculados(dsl, acuerdo.grupoId()).stream()
                                            .map(UUID::toString)
                                            .toList()),
                            correlacion));
            return freno;
        });
    }

    private static ContextoSesion sistema(ContextoSesion ctx) {
        return ContextoSesion.deSistema(ctx.usuarioId(), new Traza(ctx.traza().id()));
    }
}
