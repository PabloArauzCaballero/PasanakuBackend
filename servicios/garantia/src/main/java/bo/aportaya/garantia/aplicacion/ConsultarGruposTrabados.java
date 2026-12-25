package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.CuadreDeDisolucion;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.dominio.ReemplazoVivo;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.GruposTrabadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-66 y CU-67 · «Grupos en problemas», solo lectura: que grupos estan trabados por alguien que no paga, en que quedo cada
 * expediente, y cuanto recibiria o deberia cada integrante si se disolviera. No escribe nada del dominio; si deja una fila
 * de rastro por cada persona cuyo atraso o cuyas cifras se miraron (D9): sin rastro no se lee.
 */
@Service
public class ConsultarGruposTrabados {

    private static final String HISTORIAL = "HISTORIAL_PAGOS";
    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final GruposTrabadosRepositorio grupos;
    private final ExpedienteRepositorio expedientes;
    private final FirmezaDelExpediente firmeza;
    private final CU67DisolverConCifrasDeSusDuenos cifras;
    private final TitularDelParticipante titulares;
    private final InterruptorDeReemplazoYDisolucion interruptor;
    private final Reloj reloj;

    public ConsultarGruposTrabados(
            Datos datos,
            TransactionTemplate transaccion,
            GruposTrabadosRepositorio grupos,
            ExpedienteRepositorio expedientes,
            FirmezaDelExpediente firmeza,
            CU67DisolverConCifrasDeSusDuenos cifras,
            TitularDelParticipante titulares,
            InterruptorDeReemplazoYDisolucion interruptor,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.grupos = grupos;
        this.expedientes = expedientes;
        this.firmeza = firmeza;
        this.cifras = cifras;
        this.titulares = titulares;
        this.interruptor = interruptor;
        this.reloj = reloj;
    }

    public record Atraso(
            UUID expedienteId,
            String codigo,
            String estado,
            Situacion situacion,
            int diasDeAtraso,
            Dinero monto,
            boolean frenaLaEntrega,
            OffsetDateTime limiteDeDescargo,
            Optional<ReemplazoVivo> reemplazo) {}

    public record Grupo(UUID grupoId, OffsetDateTime desde, List<Atraso> atrasos) {}

    /** {@code accionesHabilitadas}: si ejecutar un reemplazo y disolver estan prendidos; la pantalla lo dice. */
    public record Pagina(List<Grupo> items, long total, boolean accionesHabilitadas) {}

    public Pagina listar(int pagina, int limite, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        // Como sistema (el permiso ya se exigio): los expedientes son de otras personas y la politica de fila los
        // oculta.
        return transaccion.execute(t -> datos.conContexto(ctx.comoSistema(), dsl -> {
            Set<UUID> personas = new LinkedHashSet<>();
            List<Grupo> salida = new ArrayList<>();
            for (UUID grupoId : grupos.pagina(dsl, limite, (pagina - 1) * limite)) {
                var abiertos = grupos.delGrupo(dsl, grupoId);
                List<Atraso> atrasos = new ArrayList<>();
                for (var a : abiertos) {
                    var e = expedientes.ver(dsl, a.expedienteId()).orElseThrow();
                    personas.add(e.usuarioId());
                    atrasos.add(new Atraso(
                            e.id(),
                            e.codigoExpediente(),
                            expedientes.estadoCorriente(dsl, e.id()),
                            firmeza.de(dsl, e, ahora),
                            a.diasAlDetectar()
                                    + (int) Duration.between(a.detectadoEn(), ahora)
                                            .toDays(),
                            e.montoInvolucrado(),
                            a.frenaLaEntrega(),
                            e.fechaLimiteSubsanacion(),
                            grupos.reemplazoDe(dsl, e.id())));
                }
                salida.add(new Grupo(grupoId, abiertos.getFirst().detectadoEn(), List.copyOf(atrasos)));
            }
            dejarRastro(dsl, personas, "CU-66: grupos trabados por falta de pago", ctx, ipOrigen, ahora);
            return new Pagina(List.copyOf(salida), grupos.contar(dsl), interruptor.habilitado());
        }));
    }

    /**
     * Cuanto recibiria cada uno, con las cifras de sus duenos y el mismo reparto que usaria la disolucion. No guarda nada.
     * Si no se sabe de quien es una cifra no se muestra ninguna: no habria a nombre de quien dejar el rastro.
     */
    public CuadreDeDisolucion.Resultado vistaPrevia(UUID grupoId, ContextoSesion ctx, String ipOrigen) {
        var leidas = cifras.leer(grupoId);
        var resultado = CuadreDeDisolucion.calcular(leidas.masaDisponible(), leidas.posiciones());
        Set<UUID> personas = new LinkedHashSet<>();
        for (var p : leidas.posiciones()) {
            personas.add(titulares
                    .usuarioDe(p.participanteId())
                    .orElseThrow(() -> new ServicioNoDisponible(
                            CodigoError.de(67, 8),
                            "No pudimos confirmar de quien es cada parte: no mostramos la vista previa. Proba de nuevo.",
                            REINTENTAR_EN_SEGUNDOS)));
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        transaccion.executeWithoutResult(t -> datos.conContexto(ctx.comoSistema(), dsl -> {
            dejarRastro(dsl, personas, "CU-67: vista previa de una disolucion", ctx, ipOrigen, ahora);
            return null;
        }));
        return resultado;
    }

    private static void dejarRastro(
            DSLContext dsl,
            Set<UUID> personas,
            String motivo,
            ContextoSesion ctx,
            String ipOrigen,
            OffsetDateTime ahora) {
        personas.forEach(p -> RastroDeLectura.registrar(dsl, ctx.usuarioId(), p, HISTORIAL, motivo, ipOrigen, ahora));
    }
}
