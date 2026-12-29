package bo.aportaya.cumplimiento.cribados;

import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuentesDelCribado.NoDisponible;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * DOBLES DECLARADOS (regla 65) de identidad y kyc, mientras sus rutas no existen. Correcto: contestan; limite: persona sin
 * documento comparable o sin cuenta, paginas; invalido: caidos. Todo dato es SINTETICO.
 */
final class DoblesDelCribado implements PersonasDeIdentidad, DocumentosEnKyc {

    /** El mismo orden que PostgreSQL para uuid: el del texto. */
    final TreeMap<String, Persona> personas = new TreeMap<>();

    final TreeMap<String, DocumentoNormalizado> documentos = new TreeMap<>();
    boolean identidadCaida;
    boolean kycCaido;

    void persona(UUID id, String nombre, String documento, LocalDate nacimiento) {
        personas.put(id.toString(), new Persona(id, nombre, Optional.ofNullable(nacimiento)));
        if (documento != null) {
            documentos.put(id.toString(), DocumentoNormalizado.de(documento));
        }
    }

    @Override
    public List<Persona> despuesDe(Optional<UUID> ultimo, int limite) {
        exigir(!identidadCaida, "identidad");
        var desde = ultimo.map(u -> personas.tailMap(u.toString(), false)).orElse(personas);
        return desde.values().stream().limit(limite).toList();
    }

    @Override
    public List<Persona> de(Collection<UUID> usuarioIds) {
        exigir(!identidadCaida, "identidad");
        return usuarioIds.stream()
                .map(u -> personas.get(u.toString()))
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Override
    public boolean puedeComparar() {
        return true;
    }

    @Override
    public boolean informaLaPrimeraAprobacion() {
        return true;
    }

    @Override
    public List<Coincidencia> coincidencias(List<DocumentoNormalizado> deLasListas) {
        exigir(!kycCaido, "kyc");
        List<Coincidencia> salida = new ArrayList<>();
        for (int i = 0; i < deLasListas.size(); i++) {
            for (var d : documentos.entrySet()) {
                var comparacion = d.getValue().comparar(deLasListas.get(i));
                if (comparacion != DocumentoNormalizado.Comparacion.DISTINTO) {
                    salida.add(new Coincidencia(i, UUID.fromString(d.getKey()), comparacion));
                }
            }
        }
        return salida;
    }

    @Override
    public Set<UUID> sinComparar(Collection<UUID> usuarioIds) {
        exigir(!kycCaido, "kyc");
        return usuarioIds.stream()
                .filter(u -> !documentos.containsKey(u.toString()))
                .collect(Collectors.toSet());
    }

    private static void exigir(boolean arriba, String quien) {
        if (!arriba) {
            throw new NoDisponible(quien + " no contesta (doble)");
        }
    }
}
