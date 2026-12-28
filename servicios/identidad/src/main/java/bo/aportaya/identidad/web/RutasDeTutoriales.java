package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134ExportarPadron;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo;
import bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales;
import bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.Avance;
import bo.aportaya.identidad.dominio.ProgresoDeTutorialFila;
import bo.aportaya.identidad.web.generado.modelo.ProgresoDeTutorial;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * ADR-045 · progreso de los tutoriales guiados de la persona de la sesion (backoffice y app). Vive bajo {@code /identidad}
 * (prefijo reservado de este servicio) y por eso es parte de {@code IdentidadApi}, que atiende {@link IdentidadController}; queda
 * en su propia clase. Traduce y delega: el dueño sale de la sesion y ninguna ruta ni cuerpo trae un identificador de usuario.
 */
abstract class RutasDeTutoriales extends RutasDeContactoEnGrupo {

    private final SesionDeLaPeticion sesionActual;
    private ProgresoDeTutoriales progreso;

    protected RutasDeTutoriales(
            ConsultarContactoEnGrupo contactos,
            SesionDeLaPeticion sesion,
            CU134ConsultarParticipante consulta,
            CU134GestionarMedida medidas,
            CU134LiberarEntrega liberacion,
            CU134ExplicarMedida textos,
            CU134ResolverApelacion apelaciones,
            CU134ExportarPadron padron,
            HttpServletRequest peticion) {
        super(contactos, sesion, consulta, medidas, liberacion, textos, apelaciones, padron, peticion);
        this.sesionActual = sesion;
    }

    /** Por setter, como las demas piezas de la cadena: el constructor del controlador concreto no crece. */
    @Autowired
    void conProgresoDeTutoriales(ProgresoDeTutoriales progreso) {
        this.progreso = progreso;
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"BACKOFFICE", "OPERADOR", "PORTAL_SOCIO"})
    public ResponseEntity<List<ProgresoDeTutorial>> listarProgresoDeTutoriales() {
        return ResponseEntity.ok(progreso.listar(sesionActual.actual()).stream()
                .map(RutasDeTutoriales::salida)
                .toList());
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"BACKOFFICE", "OPERADOR", "PORTAL_SOCIO"})
    public ResponseEntity<ProgresoDeTutorial> guardarProgresoDeTutorial(
            UUID idempotencyKey, String tutorialId, ProgresoDeTutorial cuerpo) {
        if (!tutorialId.equals(cuerpo.getTutorialId())) {
            // La ruta fija el tutorial: un cuerpo que apunta a otro es un pedido mal armado, no una regla de negocio.
            throw new ConstraintViolationException("tutorialId distinto del de la ruta", Set.of());
        }
        ProgresoDeTutorialFila guardada = progreso.guardar(
                new Avance(
                        cuerpo.getTutorialId(),
                        cuerpo.getVersion(),
                        cuerpo.getEstado().getValue(),
                        cuerpo.getPasoId(),
                        cuerpo.getIndice(),
                        cuerpo.getIniciadoEn(),
                        cuerpo.getTerminadoEn(),
                        cuerpo.getUltimaInteraccion(),
                        cuerpo.getRepeticiones() == null ? 0 : cuerpo.getRepeticiones()),
                sesionActual.actual());
        return ResponseEntity.ok(salida(guardada));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"BACKOFFICE", "OPERADOR", "PORTAL_SOCIO"})
    public ResponseEntity<Void> reiniciarProgresoDeTutorial(String tutorialId) {
        progreso.reiniciar(tutorialId, sesionActual.actual());
        return ResponseEntity.noContent().build();
    }

    private static ProgresoDeTutorial salida(ProgresoDeTutorialFila f) {
        var s = new ProgresoDeTutorial(
                f.tutorialId(),
                f.version(),
                ProgresoDeTutorial.EstadoEnum.fromValue(f.estado()),
                f.indice(),
                f.iniciadoEn(),
                f.ultimaInteraccion());
        s.setPasoId(f.pasoId());
        s.setTerminadoEn(f.terminadoEn());
        s.setRepeticiones(f.repeticiones());
        return s;
    }
}
