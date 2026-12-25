package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-02 · la verificacion de quien abrio su cuenta sin documento (2026-10-17).
 *
 * <p>El alta ya no exige el carnet: la persona conoce la app primero y envia su documento
 * cuando quiere operar con dinero. Este caso de uso hace lo que el alta hacia con el
 * documento —validar vigencia y duplicado, guardarlo y abrir la verificacion BASICO—, todo en
 * una transaccion. La aprobacion sigue siendo de una persona revisora.
 *
 * <p>H4.S3.M4: se mudo de identidad, y kyc no puede tocar {@code identidad.usuario}. La precondicion «la cuenta todavia
 * no tiene verificacion» ya no va en el UPDATE de la cuenta ({@code INCOMPLETO_KYC → PENDIENTE_VERIFICACION}): con el
 * candado del titular tomado, si ya tiene documento o una verificacion abierta es {@code AP-CU01-12}. La transicion de
 * la cuenta la hace identidad al consumir {@code kyc.verificacion_iniciada}, que se emite en esta misma transaccion.
 *
 * <p>Quien llama ya comprobo que la sesion es del titular. Corre con el contexto del proceso
 * del alta porque escribe las mismas filas que el alta.
 */
@Service
public class CU02IniciarVerificacion {

    /** El mismo proceso del sistema que el alta: escribe las mismas filas. */
    public static final UUID PROCESO_DE_ALTA = UUID.fromString("00000000-0000-4000-8000-000000000001");

    private final Datos datos;
    private final RegistroRepositorio registros;
    private final AperturaDelExpediente apertura;
    private final Reloj reloj;

    public CU02IniciarVerificacion(
            Datos datos, RegistroRepositorio registros, AperturaDelExpediente apertura, Reloj reloj) {
        this.datos = datos;
        this.registros = registros;
        this.apertura = apertura;
        this.reloj = reloj;
    }

    @Transactional
    public UUID ejecutar(UUID usuarioId, DocumentoDeIdentidad documento, String numeroCifrado, String trazaId) {
        if (documento.fechaExpiracion() == null) {
            throw new ErrorDeNegocio(CodigoError.de(1, 10), "Falta la fecha de vencimiento de tu documento.");
        }
        if (documento.vencidoAl(reloj.hoy())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 7), "Tu documento esta vencido. Para verificarte hace falta uno vigente.");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        Traza traza = new Traza(trazaId);
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO_DE_ALTA, traza);
        return datos.conContexto(ctx, dsl -> {
            // Primero el candado del titular: dos envios que se cruzan no abren dos verificaciones,
            // el segundo espera y despues ve la primera.
            registros.bloquearExpedienteDe(dsl, usuarioId);
            // F1.L4.M20: con una verificacion que termino mal (RECHAZADA o VENCIDA) y ninguna abierta, la persona
            // RECAPTURA: se abre una verificacion nueva y la anterior queda tal cual con su evidencia.
            if (registros.tieneExpediente(dsl, usuarioId) && !registros.puedeRecapturar(dsl, usuarioId)) {
                throw AperturaDelExpediente.yaIniciada();
            }
            return apertura.abrir(dsl, usuarioId, documento, numeroCifrado, ahora, traza);
        });
    }
}
