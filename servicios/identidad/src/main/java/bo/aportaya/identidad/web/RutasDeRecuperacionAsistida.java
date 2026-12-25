package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU09ConfirmarClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CU09FrenarRecuperacionAsistida;
import bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda;
import bo.aportaya.identidad.web.generado.modelo.EntradaCodigoDeRecuperacion;
import bo.aportaya.identidad.web.generado.modelo.EntradaPedidoDeRecuperacionAsistida;
import bo.aportaya.identidad.web.generado.modelo.EstadoDeRecuperacionAsistida;
import bo.aportaya.identidad.web.generado.modelo.RecuperacionEnEspera;
import bo.aportaya.identidad.web.generado.modelo.SalidaCodigoDeRecuperacionAsistida;
import bo.aportaya.identidad.web.generado.modelo.SalidaCredencialDeRecuperacion;
import bo.aportaya.identidad.web.generado.modelo.SalidaFrenoDeRecuperacion;
import bo.aportaya.identidad.web.generado.modelo.SalidaPedidoDeClaveOlvidada;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.validation.ConstraintViolationException;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * {@code /cuenta/recuperacion-asistida*} (CU-09 §4b): quien perdio el telefono o el correo, sin sesion; y el freno de la
 * duena, con la suya. Traduce y delega. {@link CuentaController} la completa.
 */
abstract class RutasDeRecuperacionAsistida extends RutasDeClaveOlvidada {

    static final String MENSAJE_ASISTIDA =
            "Te mandamos un codigo al correo nuevo. Revisa tambien la carpeta de no deseados.";
    private static final Set<String> CARAS = Set.of("ANVERSO", "REVERSO", "SELFIE");

    private CU09RecuperarConAyuda ayuda;
    private CU09FrenarRecuperacionAsistida freno;
    private SesionDeLaPeticion sesionDeLaDuena;

    @Autowired
    void conRecuperacionAsistida(
            CU09RecuperarConAyuda conAyuda, CU09FrenarRecuperacionAsistida frenar, SesionDeLaPeticion sesion) {
        this.ayuda = conAyuda;
        this.freno = frenar;
        this.sesionDeLaDuena = sesion;
    }

    @Override
    @Publico("CU-09 §4b: quien perdio el telefono no tiene sesion; la respuesta no dice si la cuenta existe")
    public ResponseEntity<SalidaPedidoDeClaveOlvidada> pedirRecuperacionAsistida(
            EntradaPedidoDeRecuperacionAsistida cuerpo) {
        Traza.marcarCasoDeUso("CU-09", "asistida-pedir");
        boolean hayTelefono = cuerpo.getTelefonoE164() != null;
        boolean hayCorreo = cuerpo.getCorreo() != null && !cuerpo.getCorreo().isBlank();
        if (hayTelefono == hayCorreo) {
            throw new ConstraintViolationException("telefonoE164 o correo, exactamente uno", Set.of());
        }
        var recibido = ayuda.solicitar(
                new CU09RecuperarConAyuda.Solicitud(
                        cuerpo.getPedidoId(),
                        hayTelefono ? cuerpo.getTelefonoE164() : cuerpo.getCorreo(),
                        cuerpo.getCorreoNuevo(),
                        Boolean.TRUE.equals(cuerpo.getPerdioAutenticador()),
                        cuerpo.getHuellaDispositivo()),
                origenDelPedido());
        return ResponseEntity.accepted()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SalidaPedidoDeClaveOlvidada(
                        MENSAJE_ASISTIDA, recibido.vigenciaSegundos(), recibido.esperaParaReenviarSegundos()));
    }

    @Override
    @Publico("CU-09 §4b: la credencial es el codigo de un solo uso del correo nuevo")
    public ResponseEntity<SalidaCredencialDeRecuperacion> confirmarCorreoDeRecuperacion(
            UUID id, EntradaCodigoDeRecuperacion cuerpo) {
        // El rechazo se convierte en 422 DESPUES del commit: el intento errado queda contado.
        String credencial = ayuda.confirmarCorreo(id, cuerpo.getCodigo(), origenDelPedido())
                .orElseThrow(CU09ConfirmarClaveOlvidada::codigoInvalido);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SalidaCredencialDeRecuperacion(credencial));
    }

    @Override
    @Publico("CU-09 §4b: exige la credencial del pedido, que solo tiene el telefono que lo hizo")
    public ResponseEntity<EstadoDeRecuperacionAsistida> subirFotoDeRecuperacion(
            UUID id, String credencial, String cara, MultipartFile archivo) {
        if (!CARAS.contains(cara)) {
            throw new ConstraintViolationException("cara desconocida", Set.of());
        }
        try {
            return estado(ayuda.subirFoto(
                    id,
                    credencial,
                    cara,
                    new ContenidoEntrante(archivo.getInputStream(), archivo.getSize(), archivo.getOriginalFilename()),
                    origenDelPedido()));
        } catch (IOException e) {
            throw new ErrorDeDominio("Se corto la subida de la foto. Probá de nuevo.", e);
        }
    }

    @Override
    @Publico("CU-09 §4b: exige la credencial del pedido")
    public ResponseEntity<EstadoDeRecuperacionAsistida> enviarRecuperacionAsistida(UUID id, String credencial) {
        return estado(ayuda.enviar(id, credencial, origenDelPedido()));
    }

    @Override
    @Publico("CU-09 §4b: exige la credencial del pedido")
    public ResponseEntity<EstadoDeRecuperacionAsistida> consultarRecuperacionAsistida(UUID id, String credencial) {
        return estado(ayuda.consultar(id, credencial, origenDelPedido()));
    }

    @Override
    @Publico("CU-09 §4b: exige la credencial del pedido, las dos firmas del equipo y la espera cumplida")
    public ResponseEntity<SalidaCodigoDeRecuperacionAsistida> pedirCodigoDeRecuperacionAsistida(
            UUID id, String credencial) {
        var emitido = ayuda.pedirCodigoFinal(id, credencial, origenDelPedido());
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SalidaCodigoDeRecuperacionAsistida(
                        emitido.pedidoId(), emitido.vigenciaSegundos(), emitido.esperaSegundos()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<RecuperacionEnEspera> consultarRecuperacionEnEspera() {
        return ResponseEntity.ok(new RecuperacionEnEspera()
                .habilitadaDesde(freno.enEspera(sesionDeLaDuena.actual()).orElse(null)));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaFrenoDeRecuperacion> frenarRecuperacionAsistida() {
        Traza.marcarCasoDeUso("CU-09", "asistida-frenar");
        var hecho = freno.frenar(sesionDeLaDuena.actual());
        return ResponseEntity.ok(new SalidaFrenoDeRecuperacion(hecho.frenadas())
                .pasoAlEquipo(hecho.pasoAlEquipo())
                .resuelvenAntesDe(hecho.resuelvenAntesDe()));
    }

    private static ResponseEntity<EstadoDeRecuperacionAsistida> estado(CU09RecuperarConAyuda.Estado e) {
        List<EstadoDeRecuperacionAsistida.FotosEnum> fotos = e.fotos().stream()
                .map(EstadoDeRecuperacionAsistida.FotosEnum::fromValue)
                .toList();
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new EstadoDeRecuperacionAsistida(
                                EstadoDeRecuperacionAsistida.EstadoEnum.fromValue(e.estado()), fotos)
                        .habilitadaDesde(e.habilitadaDesde())
                        .resuelvenAntesDe(e.resuelvenAntesDe())
                        .comprobacionesQueFaltan(e.comprobacionesQueFaltan()));
    }
}
