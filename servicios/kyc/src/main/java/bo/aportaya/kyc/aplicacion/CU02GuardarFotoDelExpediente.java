package bo.aportaya.kyc.aplicacion;

import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.dominio.CupoDeMemoria;
import java.io.InputStream;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-02 · guarda una foto del expediente: el anverso, el reverso o la prueba de vida.
 *
 * <p><b>Primero el archivo, despues la fila.</b> Se sube al almacen y recien con la
 * clave y el hash en la mano se toca la base. Al reves, un fallo del almacen dejaria
 * una fila apuntando a un objeto que no existe — y esa fila es evidencia legal.
 *
 * <p>Si el almacen guarda y la base falla, queda un objeto huerfano: eso es
 * recuperable (el barrido de retencion lo encuentra sin referencia) y una fila rota no.
 *
 * <p><b>Una carpeta por persona.</b> Las cinco fotos caen en
 * {@code identidad/<usuarioId>/} con el nombre de la cara adelante
 * ({@code anverso-…}, {@code reverso-…}, {@code selfie-…}, {@code perfil-izquierdo-…},
 * {@code perfil-derecho-…}): el expediente de alguien se ve listando una carpeta, sin
 * leer dos tablas para juntar cinco claves sueltas.
 *
 * <p>H4.S3.M4: se mudo de identidad sin cambios. La carpeta sigue siendo {@code identidad/<usuarioId>/}: las claves
 * ya guardadas la llevan y el objeto cambia de dueno, no de lugar (AMB-F1).
 */
@Service
public class CU02GuardarFotoDelExpediente {

    /** El proceso del sistema que corre esto: el alta todavia no tiene sesion. */
    public static final UUID PROCESO_EXPEDIENTE = UUID.fromString("00000000-0000-4000-8000-000000000002");

    private final AlmacenDeArchivos almacen;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CU02GuardarFotoDelExpediente.class);

    private final AnotarFotoEnExpediente anotar;
    private final VerificacionAutomatica automatica;

    public CU02GuardarFotoDelExpediente(
            AlmacenDeArchivos almacen, AnotarFotoEnExpediente anotar, VerificacionAutomatica automatica) {
        this.almacen = almacen;
        this.anotar = anotar;
        this.automatica = automatica;
    }

    public ArchivoGuardado ejecutar(
            UUID usuarioId, Cara cara, InputStream contenido, long bytes, String nombre, String trazaId) {
        AmbitoArchivo.IDENTIDAD.exigirQueQuepa(bytes);
        ArchivoGuardado guardado = CupoDeMemoria.DE_SUBIDAS.con(
                bytes,
                () -> almacen.guardar(
                        new ContenidoEntrante(contenido, bytes, nombre),
                        AmbitoArchivo.IDENTIDAD,
                        DestinoDeObjeto.deExpediente(usuarioId, cara.etiqueta())));
        anotar.ejecutar(usuarioId, cara, guardado, trazaId);
        // H3.S5.M1: con la ultima foto, el verificador automatico puede aprobar lo claro. Es mejor esfuerzo: la foto ya
        // quedo guardada y un fallo aqui deja el expediente en la bandeja, que es donde estaba.
        try {
            automatica.alCompletarse(usuarioId, trazaId);
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "H3.S5.M1 · la verificacion automatica no corrio ({})",
                    fallo.getClass().getSimpleName());
        }
        return guardado;
    }

    /**
     * Las cinco fotos del expediente. El anverso y el reverso van a
     * {@code documento_identidad}; la selfie y los dos perfiles van a
     * {@code verificacion_kyc} — son la prueba de vida, no el papel.
     */
    public enum Cara {
        ANVERSO,
        REVERSO,
        SELFIE,
        PERFIL_IZQUIERDO,
        PERFIL_DERECHO;

        /**
         * El nombre como tramo de ruta: {@link DestinoDeObjeto} rechaza el guion
         * bajo, asi que {@code PERFIL_IZQUIERDO} se escribe {@code perfil-izquierdo}.
         */
        public String etiqueta() {
            return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        }
    }
}
