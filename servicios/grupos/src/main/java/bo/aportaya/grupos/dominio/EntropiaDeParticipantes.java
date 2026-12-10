package bo.aportaya.grupos.dominio;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.SorteoVerificable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * l3l5 H1.S2.M7 (F1.L5.M20) · Sorteo con entropias reveladas: compromiso-revelacion de los participantes.
 *
 * <p>Hasta aca la entropia del sorteo era solo la del {@link SnapshotDeSorteo}: nadie mas la aportaba, asi que quien
 * arma el snapshot podia, en teoria, probar plantelas hasta que el orden le conviniera. Con este protocolo cada
 * participante aporta la suya en dos fases, y ninguno puede elegirla mirando la de los demas:
 *
 * <ol>
 *   <li><b>Compromiso</b>: antes de que nadie revele, cada cupo publica {@code SHA-256(valor, nonce)}.
 *   <li><b>Revelacion</b>: cada cupo muestra {@code valor} y {@code nonce}. Si no abren el compromiso, o no revelan, su
 *       aporte se OMITE (queda listado en {@link Cierre#omitidos()}) y el sorteo sigue: un participante que se calla no
 *       puede trabar el sorteo ni usar el silencio para elegir entre dos resultados sin que se vea.
 * </ol>
 *
 * <p>El resultado es un {@link DesempateSorteado} comun y corriente: las entropias van en la lista de siempre (la del
 * snapshot primero, despues una por participante ordenadas por cupo), asi {@link DesempateSorteado#verifica} lo
 * verifica sin cambios y {@code transparencia} no tiene que enterarse. La version del protocolo es {@link #ALGORITMO}
 * y es la que iria en {@code sorteo_turnos.algoritmo}.
 *
 * <p>Este es el DOMINIO. Los endpoints de compromiso y revelacion y su tabla no existen todavia: ver el reporte de
 * {@code dec7-tanda2-a}.
 */
public final class EntropiaDeParticipantes {

    /** Distinto de {@link DesempateSorteado#ALGORITMO}: un sorteo con entropias de participantes no se confunde con uno sin ellas. */
    public static final String ALGORITMO = "FISHER_YATES_SHA256_ENTROPIA_PARTICIPANTES";

    private static final char SEPARADOR = '\n';

    private EntropiaDeParticipantes() {}

    /** Lo que el cupo publica en la fase 1. */
    public static String compromisoDe(String valor, String nonce) {
        exigirTexto(valor, "El valor de la entropia es obligatorio.");
        exigirTexto(nonce, "El nonce de la entropia es obligatorio.");
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((valor + SEPARADOR + nonce).getBytes(StandardCharsets.UTF_8));
            var sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no esta disponible", e);
        }
    }

    /** La fase 2: lo revelado abre el compromiso. Comparacion en tiempo constante. */
    public static boolean abre(String compromiso, String valor, String nonce) {
        if (compromiso == null || valor == null || valor.isBlank() || nonce == null || nonce.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                compromiso.getBytes(StandardCharsets.UTF_8),
                compromisoDe(valor, nonce).getBytes(StandardCharsets.UTF_8));
    }

    /** Revelacion de un cupo. */
    public record Revelacion(String valor, String nonce) {}

    /** El aporte de un cupo: su compromiso y, si llego, su revelacion. */
    public record Aporte(UUID cupoId, String compromiso, Optional<Revelacion> revelacion) {
        public Aporte {
            if (cupoId == null) {
                throw new ErrorDeDominio("El aporte de entropia necesita su cupo.");
            }
            exigirTexto(compromiso, "El compromiso de entropia es obligatorio.");
            revelacion = revelacion == null ? Optional.empty() : revelacion;
        }
    }

    /**
     * @param entropias la lista que se publica y se hashea: snapshot primero, despues una por participante que abrio
     * @param cuposQueAportaron los cupos cuya entropia entro, en el orden de {@code entropias}
     * @param omitidos los cupos que se comprometieron y no revelaron o revelaron algo que no abre su compromiso
     */
    public record Cierre(List<String> entropias, List<UUID> cuposQueAportaron, List<UUID> omitidos) {}

    /**
     * Cierra la fase de revelacion.
     *
     * @throws ErrorDeDominio si un cupo aparece dos veces, si un cupo no es del plantel congelado o si falta el
     *     compromiso: un compromiso ajeno al plantel permitiria meter entropia de quien no participa del sorteo
     */
    public static Cierre cerrar(List<Aporte> aportes, SnapshotDeSorteo snapshot) {
        Set<UUID> plantel = new HashSet<>();
        snapshot.cuposEnOrden().forEach(plantel::add);
        Set<UUID> vistos = new HashSet<>();
        for (Aporte a : aportes) {
            if (!plantel.contains(a.cupoId())) {
                throw new ErrorDeDominio("Ese cupo no es del plantel del sorteo: su entropia no entra.");
            }
            if (!vistos.add(a.cupoId())) {
                throw new ErrorDeDominio("Cada cupo aporta una sola entropia.");
            }
        }
        var ordenados = new ArrayList<>(aportes);
        ordenados.sort(Comparator.comparing(a -> a.cupoId().toString()));

        List<String> entropias = new ArrayList<>();
        entropias.add(snapshot.entropia());
        List<UUID> aportaron = new ArrayList<>();
        List<UUID> omitidos = new ArrayList<>();
        for (Aporte a : ordenados) {
            var r = a.revelacion();
            if (r.isPresent() && abre(a.compromiso(), r.get().valor(), r.get().nonce())) {
                entropias.add("participante:" + a.cupoId() + SEPARADOR + r.get().valor());
                aportaron.add(a.cupoId());
            } else {
                omitidos.add(a.cupoId());
            }
        }
        return new Cierre(List.copyOf(entropias), List.copyOf(aportaron), List.copyOf(omitidos));
    }

    /** Sortea con las entropias ya cerradas. El resultado lo verifica {@link DesempateSorteado#verifica} sin cambios. */
    public static DesempateSorteado sortear(String semilla, Cierre cierre, SnapshotDeSorteo snapshot) {
        String hash = SorteoVerificable.hashDelCompromiso(semilla, cierre.entropias());
        return new DesempateSorteado(
                semilla,
                hash,
                cierre.entropias(),
                SorteoVerificable.barajarDeterminista(semilla, snapshot.cuposEnOrden()));
    }

    private static void exigirTexto(String s, String mensaje) {
        if (s == null || s.isBlank()) {
            throw new ErrorDeDominio(mensaje);
        }
    }
}
