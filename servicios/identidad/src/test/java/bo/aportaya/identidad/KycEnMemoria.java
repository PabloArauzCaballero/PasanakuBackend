package bo.aportaya.identidad;

import bo.aportaya.identidad.dominio.DocumentoDeIdentidad;
import bo.aportaya.identidad.dominio.puertos.AprobadasEnKyc;
import bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DOBLE DECLARADO (regla 65) de {@link ExpedienteEnKyc}: el contrato de las rutas internas {@code /kyc/...} de
 * {@code kyc.yaml}, en memoria. NO es kyc: las pruebas de identidad que lo usan verifican la parte de identidad del alta
 * y de la confirmacion de correo contra este doble; el contrato real lo prueban las pruebas de kyc y, de punta a punta,
 * H4.S3.M6.
 *
 * <p>Los tres niveles del contrato:
 *
 * <ul>
 *   <li><b>correcto</b>: guarda el documento por persona y lo devuelve; el mismo documento de la misma persona es la
 *       misma verificacion (idempotente);
 *   <li><b>limite</b>: el documento de OTRA persona responde {@code AP-CU01-03} campo documento, como el indice UNIQUE de
 *       kyc; {@link #ganarDocumentoEnElMedio} simula que otra alta lo gano entre la pregunta y el registro;
 *   <li><b>invalido</b>: {@link #caerse} y {@link #caerseAlRegistrar} simulan a kyc caido ({@code AP-CU01-13}).
 * </ul>
 */
public final class KycEnMemoria implements ExpedienteEnKyc, AprobadasEnKyc {

    private record Clave(String hashNumero, String lugarExpedicion) {}

    private final Map<Clave, UUID> duenos = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> verificaciones = new ConcurrentHashMap<>();
    private final Map<UUID, DocumentoDeIdentidad> documentos = new ConcurrentHashMap<>();
    private final Map<String, BorradorDelAlta> borradores = new ConcurrentHashMap<>();
    private final List<String> borradoresEliminados = new ArrayList<>();
    private volatile boolean caido;
    private volatile boolean caidoAlRegistrar;
    private volatile boolean ganarEnElMedio;
    private int registros;

    public void caerse() {
        caido = true;
    }

    public void caerseAlRegistrar() {
        caidoAlRegistrar = true;
    }

    public void ganarDocumentoEnElMedio() {
        ganarEnElMedio = true;
    }

    public void reponer() {
        caido = false;
        caidoAlRegistrar = false;
        ganarEnElMedio = false;
    }

    public void conBorrador(String correo, BorradorDelAlta borrador) {
        borradores.put(correo, borrador);
    }

    public boolean tieneDocumentoDe(UUID usuarioId) {
        return verificaciones.containsKey(usuarioId);
    }

    /** El documento que kyc recibio de esa persona (o null). */
    public DocumentoDeIdentidad documentoDe(UUID usuarioId) {
        return documentos.get(usuarioId);
    }

    public synchronized int registros() {
        return registros;
    }

    public synchronized List<String> borradoresEliminados() {
        return List.copyOf(borradoresEliminados);
    }

    /** F1.L4.M13: el contrato nuevo (aditivo) de kyc: si no esta libre, quien lo tiene. */
    @Override
    public DisponibilidadDelDocumento consultarDocumento(
            String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId) {
        exigirArriba();
        UUID dueno = duenos.get(new Clave(hashNumero, lugarExpedicion));
        boolean libre = dueno == null || dueno.equals(exceptoUsuarioId);
        return new DisponibilidadDelDocumento(libre, libre ? Optional.empty() : Optional.of(dueno));
    }

    @Override
    public boolean documentoDisponible(String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId) {
        exigirArriba();
        UUID dueno = duenos.get(new Clave(hashNumero, lugarExpedicion));
        return dueno == null || dueno.equals(exceptoUsuarioId);
    }

    @Override
    public synchronized UUID registrarDocumentoDelAlta(
            UUID usuarioId, DocumentoDeIdentidad documento, String numeroCifrado) {
        exigirArriba();
        if (caidoAlRegistrar) {
            throw noDisponible();
        }
        var clave = new Clave(documento.hashNumero(), documento.lugarExpedicion());
        if (ganarEnElMedio) {
            duenos.putIfAbsent(clave, UUID.randomUUID());
        }
        UUID dueno = duenos.putIfAbsent(clave, usuarioId);
        if (dueno != null && !dueno.equals(usuarioId)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 3),
                    "Ya hay una cuenta con ese documento. Podes recuperar el acceso.",
                    Map.of("campo", "documento"));
        }
        registros++;
        documentos.putIfAbsent(usuarioId, documento);
        return verificaciones.computeIfAbsent(usuarioId, u -> UUID.randomUUID());
    }

    @Override
    public BorradorDelAlta borradorDelAlta(String correo, UUID usuarioIncompleto) {
        exigirArriba();
        var borrador = borradores.getOrDefault(correo, BorradorDelAlta.vacio());
        return Objects.requireNonNullElse(borrador, BorradorDelAlta.vacio());
    }

    @Override
    public synchronized void eliminarBorrador(String correo) {
        exigirArriba();
        borradores.remove(correo);
        borradoresEliminados.add(correo);
    }

    /** El documento resumido que kyc devolveria para una cuenta incompleta (nivel limite del borrador). */
    public static BorradorDelAlta soloDocumento(DocumentoResumido documento) {
        return new BorradorDelAlta(Optional.empty(), Optional.of(documento));
    }

    private void exigirArriba() {
        if (caido) {
            throw noDisponible();
        }
    }

    private static ErrorDeNegocio noDisponible() {
        return new ErrorDeNegocio(CodigoError.de(1, 13), "kyc no responde (doble)");
    }

    /** El alta no pregunta esto: aca nadie esta aprobado. La puesta al dia tiene su propio doble. */
    @Override
    public List<Aprobada> aprobadasVigentes(Collection<UUID> usuarioIds) {
        return List.of();
    }
}
