package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuentesDelCribado.NoDisponible;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * {@code compararDocumentosDeListas} y {@code consultarDocumentosSinComparar} de {@code kyc} (contrato 1.3.0): van los
 * documentos de las listas y vuelven identificadores.
 */
final class DocumentosEnKycPorHttp implements DocumentosEnKyc {

    private static final String COINCIDENCIAS = "/kyc/documentos/coincidencias";
    private static final String SIN_COMPARAR = "/kyc/documentos/sin-comparar";

    /** El documento de una persona tiene a lo sumo 20 caracteres: uno mas largo que el tope del contrato no es de nadie. */
    private static final int NUMERO_MAS_LARGO = 40;

    private static final int RESTO_MAS_LARGO = 10;

    private final PreguntaDelCribado kyc;
    private final boolean configurado;

    DocumentosEnKycPorHttp(PreguntaDelCribado kyc, boolean configurado) {
        this.kyc = kyc;
        this.configurado = configurado;
    }

    @Override
    public boolean configurado() {
        return configurado;
    }

    /** La misma version de kyc que tiene estas rutas manda {@code primeraAprobacionEn} en su aviso (contrato 1.3.0). */
    @Override
    public boolean informaLaPrimeraAprobacion() {
        return true;
    }

    @Override
    public List<Coincidencia> coincidencias(List<DocumentoNormalizado> deLasListas) {
        List<Integer> posiciones = new ArrayList<>();
        for (int i = 0; i < deLasListas.size(); i++) {
            var d = deLasListas.get(i);
            if (!d.estaVacio() && d.numero().length() <= NUMERO_MAS_LARGO) {
                posiciones.add(i);
            }
        }
        List<Coincidencia> todas = new ArrayList<>();
        for (var tanda : PreguntaDelCribado.enTandas(posiciones)) {
            // En el cuerpo, nunca en la URL (regla 90.2.2).
            Map<String, Object> cuerpo = Map.of(
                    "documentos",
                    tanda.stream().map(i -> aContrato(deLasListas.get(i))).toList());
            todas.addAll(kyc.pedir(COINCIDENCIAS, cuerpo, "coincidencias", n -> leer(n, tanda)));
        }
        return todas;
    }

    /** Un pedido vacio alcanza: sin clave kyc contesta que no puede antes de mirar a nadie. */
    @Override
    public boolean puedeComparar() {
        try {
            kyc.pedir(SIN_COMPARAR, Map.of("usuarioIds", List.of()), "usuarioIds", JsonNode::asText);
            return true;
        } catch (SinClave falta) {
            return false;
        } catch (NoDisponible unRato) {
            return true;
        }
    }

    @Override
    public Set<UUID> sinComparar(Collection<UUID> usuarioIds) {
        Set<UUID> faltan = new HashSet<>();
        for (var tanda : PreguntaDelCribado.enTandas(List.copyOf(usuarioIds))) {
            faltan.addAll(kyc.pedir(SIN_COMPARAR, Map.of("usuarioIds", tanda), "usuarioIds", n -> {
                UUID id = UUID.fromString(n.asText());
                if (!tanda.contains(id)) {
                    throw new IllegalArgumentException("contesto por otra persona");
                }
                return id;
            }));
        }
        return faltan;
    }

    /** La posicion que contesta kyc es la del pedido; vuelve la de la lista entera. */
    private static Coincidencia leer(JsonNode n, List<Integer> tanda) {
        int posicion = n.path("posicion").asInt(-1);
        if (posicion < 0 || posicion >= tanda.size()) {
            throw new IllegalArgumentException("posicion fuera del pedido");
        }
        return new Coincidencia(
                tanda.get(posicion),
                UUID.fromString(n.path("usuarioId").asText()),
                DocumentoNormalizado.Comparacion.valueOf(n.path("comparacion").asText()));
    }

    private static Map<String, String> aContrato(DocumentoNormalizado documento) {
        Map<String, String> cuerpo = new HashMap<>();
        cuerpo.put("numero", documento.numero());
        // Una extension o un complemento que ninguna persona puede tener no suman: decide el numero.
        if (!documento.extension().isEmpty() && documento.extension().length() <= RESTO_MAS_LARGO) {
            cuerpo.put("extension", documento.extension());
        }
        if (!documento.complemento().isEmpty() && documento.complemento().length() <= RESTO_MAS_LARGO) {
            cuerpo.put("complemento", documento.complemento());
        }
        return cuerpo;
    }
}
