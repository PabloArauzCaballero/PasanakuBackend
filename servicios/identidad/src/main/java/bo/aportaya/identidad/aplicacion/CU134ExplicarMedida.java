package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Hechos;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Texto;
import bo.aportaya.identidad.dominio.RegistroDeMedida.Expediente;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-134 · lo que la persona va a leer: lo escribe un analista, lo revisa OTRA persona y recien entonces se avisa. Despues no
 * se edita: una aclaracion es un texto nuevo, con su revision y su aviso, y el plazo de descargo vuelve a empezar.
 */
@Service
public class CU134ExplicarMedida {

    private final Datos datos;
    private final MedidasDeCuentaRepositorio medidas;
    private final EfectosDeMedida efectos;
    private final Reloj reloj;

    public CU134ExplicarMedida(
            Datos datos,
            MedidasDeCuentaRepositorio medidas,
            AccesosRepositorio accesos,
            EvidenciaDeStepUp evidencias,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.medidas = medidas;
        this.efectos = new EfectosDeMedida(medidas, accesos, evidencias, outbox, datos);
        this.reloj = reloj;
    }

    @Transactional
    public CU134GestionarMedida.Vista escribir(UUID expedienteId, Hechos hechos, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            Expediente e = sinDecidir(efectos.abierto(dsl, expedienteId), ctx, ahora);
            ReglasDelTexto.escribir(efectos, dsl, e.id(), hechos, ctx, ahora);
            return efectos.vista(dsl, expedienteId);
        });
    }

    @Transactional
    public CU134GestionarMedida.Vista revisar(
            UUID expedienteId, boolean aprobado, String observacion, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            Expediente e = sinDecidir(efectos.abierto(dsl, expedienteId), ctx, ahora);
            Texto t = efectos.textos.de(dsl, e.id()).stream()
                    .filter(Texto::porRevisar)
                    .findFirst()
                    .orElseThrow(() -> ReglasDelTexto.noCorresponde("No hay ningun texto esperando revision."));
            if (ctx.usuarioId().equals(t.escritoPor())) {
                throw new ErrorDeNegocio(CodigoError.de(134, 8), "Quien escribio el texto no lo revisa (R-SEG-13).");
            }
            if (!aprobado && (observacion == null || observacion.isBlank())) {
                throw ReglasDelTexto.noCorresponde("Para devolver el texto, escribi que hay que corregir.");
            }
            efectos.textos.revisar(
                    dsl, t.id(), aprobado ? "APROBADO" : "DEVUELTO", observacion, ctx.usuarioId(), ahora);
            if (aprobado) {
                medidas.pedirAvisoNuevo(dsl, e.id());
                if ("EN_DESCARGO".equals(e.estado())) {
                    medidas.transicion(
                            dsl, e, "NOTIFICACION_PENDIENTE", ctx.usuarioId(), "Texto nuevo para la persona", ahora);
                }
                efectos.emitir(dsl, "identidad.medida_cuenta_para_avisar", e.id(), e.usuarioId(), ctx);
            }
            return efectos.vista(dsl, expedienteId);
        });
    }

    private Expediente sinDecidir(Expediente e, ContextoSesion ctx, OffsetDateTime ahora) {
        CU134ConsultarParticipante.noSobreSiMismo(ctx, e.usuarioId());
        efectos.noPrescrito(e, ahora);
        if (e.resultadoDecision() != null) {
            throw ReglasDelTexto.noCorresponde("Esta medida ya se decidio: los textos no cambian.");
        }
        return e;
    }
}
