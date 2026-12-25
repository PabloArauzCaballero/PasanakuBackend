package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H4.S3.M4 (AMB-F11) · lo que identidad le pide a kyc durante el alta CU-01: si un documento esta libre, y guardar el
 * documento del alta abriendo su verificacion. Solo lo llama identidad, con su credencial de servicio.
 *
 * <p>Hasta el corte el alta escribia usuario, documento y verificacion en una sola transaccion de identidad. Ahora
 * identidad pregunta primero ({@link #disponible}, para devolver el AP-CU01-03 de siempre sin crear la cuenta) y,
 * despues de crear la cuenta, reenvia el documento ya hasheado y cifrado ({@link #registrar}). El reintento es seguro:
 * la misma persona con el mismo documento reencuentra su verificacion y no se escribe nada nuevo.
 */
@Service
public class DocumentosDelAlta {

    private final Datos datos;
    private final RegistroRepositorio registros;
    private final AperturaDelExpediente apertura;
    private final Reloj reloj;

    public DocumentosDelAlta(Datos datos, RegistroRepositorio registros, AperturaDelExpediente apertura, Reloj reloj) {
        this.datos = datos;
        this.registros = registros;
        this.apertura = apertura;
        this.reloj = reloj;
    }

    /** {@code true} si nadie (salvo {@code exceptoUsuarioId}, la cuenta que se retoma) tiene ese documento. */
    @Transactional(readOnly = true)
    public boolean disponible(String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId, String trazaId) {
        return !datos.conContexto(
                contexto(trazaId),
                dsl -> registros.documentoYaRegistradoPorOtro(dsl, hashNumero, lugarExpedicion, exceptoUsuarioId));
    }

    /** F1.L4.M13: si esta libre y, si no, quien lo tiene (solo para que identidad le avise; nunca vuelve a la app). */
    public record Disponibilidad(boolean libre, UUID titularId) {}

    @Transactional(readOnly = true)
    public Disponibilidad disponibilidad(
            String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId, String trazaId) {
        return datos.conContexto(contexto(trazaId), dsl -> {
            var titular = registros.titularDelDocumento(dsl, hashNumero, lugarExpedicion, exceptoUsuarioId);
            return new Disponibilidad(titular.isEmpty(), titular.orElse(null));
        });
    }

    /** Lo que dejo el pedido: la verificacion y si se creo ahora (201) o ya existia (200). */
    public record Registro(UUID verificacionId, boolean creado) {}

    @Transactional
    public Registro registrar(UUID usuarioId, DocumentoDeIdentidad documento, String numeroCifrado, String trazaId) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        Traza traza = new Traza(trazaId);
        return datos.conContexto(contexto(trazaId), dsl -> {
            registros.bloquearExpedienteDe(dsl, usuarioId);
            Optional<UUID> previa = registros.verificacionDelMismoDocumento(
                    dsl, usuarioId, documento.hashNumero(), documento.lugarExpedicion());
            if (previa.isPresent()) {
                return new Registro(previa.get(), false);
            }
            if (registros.tieneExpediente(dsl, usuarioId)) {
                // La persona ya tiene OTRO documento o una verificacion abierta: no es un reintento.
                throw AperturaDelExpediente.yaIniciada();
            }
            return new Registro(apertura.abrir(dsl, usuarioId, documento, numeroCifrado, ahora, traza), true);
        });
    }

    private static ContextoSesion contexto(String trazaId) {
        return ContextoSesion.deSistema(CU02IniciarVerificacion.PROCESO_DE_ALTA, new Traza(trazaId));
    }
}
