package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.kyc.dominio.NivelCompleto;
import bo.aportaya.kyc.dominio.NivelCompleto.Situacion;
import bo.aportaya.kyc.infraestructura.NivelCompletoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-02 · quien ya esta verificado pide el nivel mas alto, el que necesita quien representa a un negocio. Abre otra
 * verificacion ({@code AVANZADO}) sobre su documento aprobado: falta la prueba de vida nueva, y la decide una persona de
 * Cumplimiento por la misma bandeja. Nunca se aprueba sola.
 *
 * <p><b>Nace apagado</b> ({@code KYC_NIVEL_COMPLETO_HABILITADO}): sube topes de dinero y ningun documento dice todavia que
 * se exige de mas para este nivel. Hoy se exige lo mismo que para el anterior.
 */
@Service
public class CU02PedirNivelCompleto {

    static final String NIVEL = "AVANZADO";
    static final String JUSTIFICACION = "CU-02: la persona consulta su pedido de nivel completo";

    private final Datos datos;
    private final RegistroRepositorio registros;
    private final NivelCompletoRepositorio pedidos;
    private final RevisionRepositorio revisiones;
    private final LecturasDelExpediente lecturas;
    private final AvisoDeVerificacionIniciada aviso;
    private final Reloj reloj;
    private final boolean habilitado;

    public CU02PedirNivelCompleto(
            Datos datos,
            RegistroRepositorio registros,
            NivelCompletoRepositorio pedidos,
            RevisionRepositorio revisiones,
            LecturasDelExpediente lecturas,
            AvisoDeVerificacionIniciada aviso,
            Reloj reloj,
            @Value("${aportaya.kyc.nivel-completo-habilitado:false}") boolean habilitado) {
        this.datos = datos;
        this.registros = registros;
        this.pedidos = pedidos;
        this.revisiones = revisiones;
        this.lecturas = lecturas;
        this.aviso = aviso;
        this.reloj = reloj;
        this.habilitado = habilitado;
    }

    /** Solo la persona (el controlador ya lo exigio). Si leyo un expediente suyo, queda en la bitacora. */
    @Transactional
    public NivelCompleto consultar(UUID usuarioId, String ip, String trazaId) {
        Traza traza = new Traza(trazaId);
        NivelCompleto estado = datos.conContexto(
                ContextoSesion.deSistema(CU02GuardarFotoDelExpediente.PROCESO_EXPEDIENTE, traza),
                dsl -> estado(dsl, usuarioId));
        if (estado.verificacionId() != null) {
            lecturas.registrarLectura(
                    usuarioId,
                    List.of(usuarioId),
                    "LECTURA",
                    JUSTIFICACION,
                    ip,
                    ContextoSesion.de(usuarioId, CU02ConsultarEstadoDeVerificacion.ROL_DE_LA_PERSONA, traza));
        }
        return estado;
    }

    /** Repetirlo con el pedido abierto o aprobado no abre otro: devuelve el que hay. */
    @Transactional
    public NivelCompleto pedir(UUID usuarioId, String trazaId) {
        Traza traza = new Traza(trazaId);
        ContextoSesion ctx = ContextoSesion.deSistema(CU02IniciarVerificacion.PROCESO_DE_ALTA, traza);
        return datos.conContexto(ctx, dsl -> {
            registros.bloquearExpedienteDe(dsl, usuarioId);
            NivelCompleto actual = estado(dsl, usuarioId);
            return switch (actual.situacion()) {
                case EN_REVISION, APROBADA -> actual;
                case NO_DISPONIBLE ->
                    throw new ErrorDeNegocio(CodigoError.de(1, 20), "Todavia no se puede pedir el nivel completo.");
                case REQUIERE_VERIFICACION ->
                    throw new ErrorDeNegocio(
                            CodigoError.de(1, 21),
                            "Primero tu identidad tiene que estar aprobada y con el documento vigente.");
                case DISPONIBLE, RECHAZADA -> abrir(dsl, usuarioId, traza);
            };
        });
    }

    private NivelCompleto abrir(DSLContext dsl, UUID usuarioId, Traza traza) {
        if (!habilitado) {
            throw new ErrorDeNegocio(CodigoError.de(1, 20), "Todavia no se puede pedir el nivel completo.");
        }
        UUID documento = pedidos.documentoAprobado(dsl, usuarioId, reloj.hoy())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(1, 21),
                        "Primero tu identidad tiene que estar aprobada y con el documento vigente."));
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        UUID id = registros.iniciarVerificacion(dsl, usuarioId, documento, NIVEL, ahora);
        aviso.emitir(dsl, id, usuarioId, NIVEL, ahora, AvisoDeVerificacionIniciada.correlacionDe(traza));
        return estado(dsl, usuarioId);
    }

    private NivelCompleto estado(DSLContext dsl, UUID usuarioId) {
        Optional<ExpedienteDeIdentidad> pedido =
                pedidos.ultimoPedido(dsl, usuarioId).flatMap(id -> revisiones.porId(dsl, id));
        if (pedido.isPresent() && pedido.get().esperaDecision()) {
            return de(Situacion.EN_REVISION, pedido.get());
        }
        if (pedido.isPresent() && "APROBADA".equals(pedido.get().estado())) {
            return de(Situacion.APROBADA, pedido.get());
        }
        if (!habilitado) {
            return NivelCompleto.sinPedido(Situacion.NO_DISPONIBLE);
        }
        if (registros.aprobadasVigentes(dsl, List.of(usuarioId), reloj.hoy()).isEmpty()) {
            return NivelCompleto.sinPedido(Situacion.REQUIERE_VERIFICACION);
        }
        return pedido.map(p -> de(Situacion.RECHAZADA, p))
                .orElseGet(() -> NivelCompleto.sinPedido(Situacion.DISPONIBLE));
    }

    private static NivelCompleto de(Situacion situacion, ExpedienteDeIdentidad e) {
        return new NivelCompleto(
                situacion, e.verificacionId(), situacion == Situacion.RECHAZADA ? e.motivoRechazo() : null, e.fotos());
    }
}
