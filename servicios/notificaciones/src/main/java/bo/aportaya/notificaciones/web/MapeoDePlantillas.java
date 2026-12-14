package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.dominio.EstadoDeCanales;
import bo.aportaya.notificaciones.dominio.PlataformaDeMensajeria;
import bo.aportaya.notificaciones.dominio.RevisionDePlantilla.Detalle;
import bo.aportaya.notificaciones.dominio.RevisionDePlantilla.Propuesta;
import bo.aportaya.notificaciones.dominio.TextoDePlantilla;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaVersionDePlantilla;
import bo.aportaya.notificaciones.web.generado.modelo.EstadoDeCanal;
import bo.aportaya.notificaciones.web.generado.modelo.ProveedorDeMensajeriaResumen;
import bo.aportaya.notificaciones.web.generado.modelo.VariableDePlantilla;
import bo.aportaya.notificaciones.web.generado.modelo.VersionDePlantillaDetalle;
import bo.aportaya.notificaciones.web.generado.modelo.VersionPropuesta;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** L11 · From the review of plantillas, the channel state and the provider registration to the contract. */
final class MapeoDePlantillas {

    private static final ObjectMapper JSON = new ObjectMapper();

    private MapeoDePlantillas() {}

    static TextoDePlantilla texto(EntradaVersionDePlantilla e) {
        return TextoDePlantilla.de(
                e.getIdioma(),
                e.getAsunto(),
                e.getCuerpo(),
                Optional.ofNullable(e.getVariables()).orElse(List.of()).stream()
                        .map(v -> new TextoDePlantilla.Variable(
                                v.getNombre(), v.getTipo().getValue()))
                        .toList());
    }

    static VersionPropuesta propuesta(Propuesta p) {
        return new VersionPropuesta(
                p.plantillaId(),
                p.versionId(),
                p.version(),
                VersionPropuesta.EstadoRevisionEnum.fromValue(p.estadoRevision()));
    }

    static VersionDePlantillaDetalle detalle(Detalle d, UUID quienConsulta) {
        return new VersionDePlantillaDetalle(
                        d.plantillaId(),
                        d.codigo(),
                        VersionDePlantillaDetalle.CanalEnum.fromValue(d.canal()),
                        d.versionId(),
                        d.version(),
                        d.idioma(),
                        d.cuerpo(),
                        variables(d.variablesJson()),
                        VersionDePlantillaDetalle.EstadoRevisionEnum.fromValue(d.estadoRevision()),
                        quienConsulta.equals(d.propuestaPor()))
                .asunto(d.asunto())
                .revisadaEn(d.revisadaEn())
                .motivoRechazo(d.motivoRechazo());
    }

    static EstadoDeCanal canal(EstadoDeCanales.DeCanal c) {
        return new EstadoDeCanal(
                EstadoDeCanal.CanalEnum.fromValue(c.canal().name()),
                EstadoDeCanal.EstadoEnum.fromValue(c.estado().name()),
                c.activos(),
                c.inactivos());
    }

    static ProveedorDeMensajeriaResumen proveedor(PlataformaDeMensajeria.Proveedor p) {
        return new ProveedorDeMensajeriaResumen(
                p.id(),
                p.codigo(),
                p.nombre(),
                p.canales(),
                p.activo(),
                p.prioridad(),
                p.salud().toPlainString());
    }

    /**
     * The stored {@code {"nombre": "tipo"}} object, in its own order. An empty array (what some test fixtures store)
     * means no variables; any other shape is a broken row, not something to guess about.
     */
    private static List<VariableDePlantilla> variables(String json) {
        try {
            JsonNode nodo = JSON.readTree(json);
            if (nodo.isArray() && nodo.isEmpty()) {
                return List.of();
            }
            if (!nodo.isObject()) {
                throw new IllegalStateException("version_plantilla.variables no es un objeto");
            }
            List<VariableDePlantilla> salida = new ArrayList<>();
            nodo.properties()
                    .forEach(e -> salida.add(new VariableDePlantilla(
                            e.getKey(),
                            VariableDePlantilla.TipoEnum.fromValue(e.getValue().asText()))));
            return salida;
        } catch (JsonProcessingException fueraDeForma) {
            throw new IllegalStateException("version_plantilla.variables fuera de forma", fueraDeForma);
        }
    }
}
