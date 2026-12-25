package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AvisoDeMedida;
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
        switch (a.hecho()) {
            case VISTO_EN_BANDEJA -> avisada(dsl, e, a, a.ocurridoEn(), Via.BANDEJA, ctx, ahora);
            case CORREO_ACEPTADO -> {
                if (correoAlcanza) {
                    var calendario = efectos.calendario(dsl, a.ocurridoEn());
                    avisada(
                            dsl,
                            e,
                            a,
                            PlazosDeMedida.valeElCorreoDesde(a.ocurridoEn(), calendario),
                            Via.CORREO,
                            ctx,
                            ahora);
                }
            }
            case CORREO_RECHAZADO -> volvio(dsl, e, a, ctx, ahora);
        }
    }

    private void avisada(
            DSLContext dsl,
            Expediente e,
            AvisoDeMedida a,
            OffsetDateTime desde,
            Via via,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        efectos.noPrescrito(e, ahora);
        ReglasDelTexto.exigirAvisable(efectos.textos.de(dsl, e.id()), a.ocurridoEn());
        var plazos = medidas.politica(dsl, e.politicaId()).plazos();
        OffsetDateTime local = desde.atZoneSameInstant(Reloj.ZONA).toOffsetDateTime();
        OffsetDateTime limite = PlazosDeMedida.limiteDescargo(local, plazos, efectos.calendario(dsl, local));
        if (avisos.avisada(dsl, e.id(), desde, limite, via) && !"EN_DESCARGO".equals(e.estado())) {
            medidas.transicion(dsl, e, "EN_DESCARGO", null, "Persona avisada: " + via, ahora);
        }
    }

    /** Solo detiene el plazo el rechazo del correo que lo habia hecho correr, y si la persona todavia no contesto. */
    private void volvio(DSLContext dsl, Expediente e, AvisoDeMedida a, ContextoSesion ctx, OffsetDateTime ahora) {
        OffsetDateTime texto = ReglasDelTexto.ultimoAprobado(efectos.textos.de(dsl, e.id()));
        if (avisos.correoAceptadoDesde(dsl, e.id(), a.mensajeId(), texto)
                && !medidas.tieneDescargoDesde(dsl, e.id(), texto)
                && avisos.dejaDeEstarAvisada(dsl, e.id())) {
            medidas.transicion(dsl, e, "NOTIFICACION_PENDIENTE", null, "El correo no llego", ahora);
        }
    }
}
