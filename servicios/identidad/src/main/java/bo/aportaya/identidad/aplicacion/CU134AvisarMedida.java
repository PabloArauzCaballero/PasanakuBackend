package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AvisoDeMedida;
import bo.aportaya.identidad.dominio.AvisoDeMedida.Hecho;
import bo.aportaya.identidad.dominio.AvisoDeMedida.SinAviso;
import bo.aportaya.identidad.dominio.AvisoDeMedida.Via;
import bo.aportaya.identidad.dominio.PlazosDeMedida;
import bo.aportaya.identidad.dominio.RegistroDeMedida.Expediente;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.AvisosDeMedidaRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-134 (regla 91.4) · desde cuando esta avisada la persona. Vale lo primero de dos cosas: que el aviso se le haya mostrado
 * en su bandeja, o que haya llegado el dia habil siguiente a un correo aceptado. Si ese correo despues se rechaza, deja de
 * valer y el plazo se detiene. Sin ninguna de las dos el plazo no corre y el caso queda en la lista de Cumplimiento.
 *
 * <p>El correo solo no alcanza ({@code correo-alcanza} en false) mientras nadie informe los que vuelven.
 */
@Service
public class CU134AvisarMedida {

    private static final Duration DESFASE_DE_RELOJ = Duration.ofMinutes(5);

    private final Datos datos;
    private final MedidasDeCuentaRepositorio medidas;
    private final AvisosDeMedidaRepositorio avisos = new AvisosDeMedidaRepositorio();
    private final EfectosDeMedida efectos;
    private final Reloj reloj;
    private final boolean correoAlcanza;

    public CU134AvisarMedida(
            Datos datos,
            MedidasDeCuentaRepositorio medidas,
            AccesosRepositorio accesos,
            EvidenciaDeStepUp evidencias,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.identidad.medidas.correo-alcanza:false}") boolean correoAlcanza) {
        this.datos = datos;
        this.medidas = medidas;
        this.efectos = new EfectosDeMedida(medidas, accesos, evidencias, outbox, datos);
        this.reloj = reloj;
        this.correoAlcanza = correoAlcanza;
    }

    /** Lo escribe el servicio de notificaciones; recibe el expediente sin las notas internas. */
    @Transactional
    public CU134GestionarMedida.Vista registrar(UUID expedienteId, AvisoDeMedida aviso, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        if (aviso.ocurridoEn().isAfter(ahora.plus(DESFASE_DE_RELOJ))) {
            throw ReglasDelTexto.falta("Ese aviso tiene una fecha que todavia no llego.");
        }
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    Expediente e = efectos.abierto(dsl, expedienteId);
                    if (avisos.anotar(dsl, e.id(), aviso, ahora) && e.resultadoDecision() == null) {
                        aplicar(dsl, e, aviso, ctx, ahora);
                    }
                    return soloElEstado(efectos.vista(dsl, expedienteId));
                }));
    }

    /** Los casos que esperan aviso, del mas viejo al mas nuevo. */
    @Transactional(readOnly = true)
    public List<SinAviso> sinAviso(UUID despuesDe, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> avisos.sinAviso(dsl, despuesDe, limite));
    }

    /** A notificaciones no le hace falta ni la causal ni lo que se le escribio a la persona. */
    private static CU134GestionarMedida.Vista soloElEstado(CU134GestionarMedida.Vista v) {
        return new CU134GestionarMedida.Vista(
                v.expediente().paraLaTitular(List.of()), List.of(), Optional.empty(), v.estadoCuenta(), List.of());
    }

    private void aplicar(DSLContext dsl, Expediente e, AvisoDeMedida a, ContextoSesion ctx, OffsetDateTime ahora) {
        if (a.hecho() == Hecho.CORREO_RECHAZADO) {
            volvio(dsl, e, a, ctx, ahora);
            return;
        }
        efectos.noPrescrito(e, ahora);
        ReglasDelTexto.exigirAvisable(efectos.textos.de(dsl, e.id()), a.ocurridoEn());
        elPrimeroQueVale(dsl, e).ifPresent(v -> avisada(dsl, e, v, ctx, ahora));
    }

    private record Vale(OffsetDateTime desde, Via via) {}

    /** Sale de TODO lo anotado y no del ultimo hecho: da igual en que orden llegaron la aceptacion, el rechazo y la bandeja. */
    private Optional<Vale> elPrimeroQueVale(DSLContext dsl, Expediente e) {
        OffsetDateTime texto = ReglasDelTexto.ultimoAprobado(efectos.textos.de(dsl, e.id()));
        return avisos.validosDesde(dsl, e.id(), texto).stream()
                .filter(v -> v.hecho() == Hecho.VISTO_EN_BANDEJA || correoAlcanza)
                .map(v -> v.hecho() == Hecho.VISTO_EN_BANDEJA
                        ? new Vale(v.ocurridoEn(), Via.BANDEJA)
                        : new Vale(
                                PlazosDeMedida.valeElCorreoDesde(
                                        v.ocurridoEn(), efectos.calendario(dsl, v.ocurridoEn())),
                                Via.CORREO))
                .min(Comparator.comparing(Vale::desde));
    }

    private void avisada(DSLContext dsl, Expediente e, Vale vale, ContextoSesion ctx, OffsetDateTime ahora) {
        var plazos = medidas.politica(dsl, e.politicaId()).plazos();
        OffsetDateTime local = vale.desde().atZoneSameInstant(Reloj.ZONA).toOffsetDateTime();
        OffsetDateTime limite = PlazosDeMedida.limiteDescargo(local, plazos, efectos.calendario(dsl, local));
        if (avisos.avisada(dsl, e.id(), vale.desde(), limite, vale.via()) && !"EN_DESCARGO".equals(e.estado())) {
            medidas.transicion(dsl, e, "EN_DESCARGO", null, "Persona avisada: " + vale.via(), ahora);
        }
    }

    /**
     * Solo cambia el plazo el rechazo del correo que lo habia hecho correr, y si la persona todavia no contesto. Si queda otro aviso
     * que vale, el plazo pasa a correr desde ese; si no, se detiene.
     */
    private void volvio(DSLContext dsl, Expediente e, AvisoDeMedida a, ContextoSesion ctx, OffsetDateTime ahora) {
        OffsetDateTime texto = ReglasDelTexto.ultimoAprobado(efectos.textos.de(dsl, e.id()));
        if (!avisos.correoAceptadoDesde(dsl, e.id(), a.mensajeId(), texto)
                || medidas.tieneDescargoDesde(dsl, e.id(), texto)
                || !avisos.dejaDeEstarAvisada(dsl, e.id())) {
            return;
        }
        var queda = elPrimeroQueVale(dsl, e);
        if (queda.isPresent()) {
            avisada(dsl, e, queda.get(), ctx, ahora);
        } else {
            medidas.transicion(dsl, e, "NOTIFICACION_PENDIENTE", null, "El correo no llego", ahora);
        }
    }
}
