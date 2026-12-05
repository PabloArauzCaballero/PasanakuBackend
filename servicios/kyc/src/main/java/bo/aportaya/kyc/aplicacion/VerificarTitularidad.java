package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.dominio.puertos.TitularesDeIdentidad;
import bo.aportaya.kyc.dominio.puertos.TitularesDeIdentidad.Titular;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Si el nombre y el documento que alguien declara son los del titular de la cuenta.
 *
 * <p><b>Contesta si coinciden; no dice cuales son.</b> Es la diferencia entre una
 * comprobacion y una fuga: devolver el nombre y el documento guardados convertiria esta
 * ruta en un directorio de clientes para cualquier servicio comprometido. El documento
 * ademas nunca sale, ni siquiera aca dentro — se guarda como hash con pimienta, asi que
 * lo que se compara son dos hashes.
 *
 * <p>La usa {@code entregas} antes de registrar una cuenta bancaria: R-SEG-02 exige que
 * la cuenta sea de quien la registra.
 *
 * <p>H4.S3.M4 (AMB-F3, AMB-F10): se mudo de identidad. El hash del documento es de kyc y se compara PRIMERO; solo si
 * coincide se le pide a identidad el nombre del titular, asi un documento equivocado no genera ni una lectura de datos
 * personales en otro servicio. Si identidad no responde, sale {@code AP-CU01-13} (entregas ya trata cualquier error como
 * «no coincide»). Sin transaccion abierta durante la llamada: la lectura del hash es su propia transaccion corta.
 */
@Service
public class VerificarTitularidad {

    static final String JUSTIFICACION = "CU-01: cotejo de titularidad (solo si o no, nunca el dato)";

    private final LecturasDelExpediente lecturas;
    private final TitularesDeIdentidad titulares;
    private final String pimienta;

    public VerificarTitularidad(
            LecturasDelExpediente lecturas,
            TitularesDeIdentidad titulares,
            @Value("${aportaya.seguridad.pimienta}") String pimienta) {
        this.lecturas = lecturas;
        this.titulares = titulares;
        this.pimienta = pimienta;
    }

    /**
     * H4.S3.M5 (90.2.7): cuando el documento coincide y identidad confirma a la persona, se compara su nombre: eso es
     * leer sus datos aunque la respuesta sea solo si o no, y queda la fila de {@code LECTURA} con quien pregunto (el
     * operador o la credencial de servicio de entregas). Un hash que no coincide no revela el documento (es de una via
     * con pimienta) y una persona que identidad no conoce no tiene datos que leer: ninguno de los dos se registra.
     *
     * @param tokenDelOperador el token de la persona que origino el cotejo (lo reenvia entregas, AMB-F15) o
     *     {@code null}: identidad deja el rastro a nombre de ese token, o del de la peticion si no vino.
     */
    public boolean coincide(
            UUID usuarioId,
            String nombreDeclarado,
            String documentoDeclarado,
            String ip,
            ContextoSesion ctx,
            String tokenDelOperador) {
        // El hash se calcula sobre el NUMERO, que es lo unico que se declara aca: el
        // cotejo de titularidad compara numeros, no extensiones.
        String hashDeclarado = DocumentoDeIdentidad.hashDeNumero(documentoDeclarado, pimienta);
        Optional<String> guardado = lecturas.hashDelDocumento(usuarioId, ctx);
        if (guardado.isEmpty() || !guardado.get().equals(hashDeclarado)) {
            // Sin documento verificado no se puede afirmar que coincide. Denegar por
            // omision (invariante 9): quien no completo su KYC no registra cuentas.
            return false;
        }
        Titular titular =
                titulares.aNombreDe(List.of(usuarioId), tokenDelOperador).get(usuarioId);
        if (titular == null) {
            return false;
        }
        lecturas.registrarLectura(ctx.usuarioId(), List.of(usuarioId), "LECTURA", JUSTIFICACION, ip, ctx);
        return normalizar(titular.nombreCompleto()).equals(normalizar(nombreDeclarado));
    }

    /** Sin tildes, sin dobles espacios y en minusculas: «José Pérez» es «Jose Perez». */
    private static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}
