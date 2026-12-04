package bo.aportaya.kyc;

import bo.aportaya.kyc.dominio.puertos.CorreoConfirmado;
import bo.aportaya.kyc.dominio.puertos.TitularesDeIdentidad;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DOBLE declarado de identidad (regla 65) para las pruebas de caso de uso de kyc: cumple el contrato de
 * {@code POST /usuarios/titulares/consulta} y {@code POST /usuarios/verificaciones/correo/{id}/comprobacion} tal como lo
 * implementa {@code IdentidadPorHttp}, en sus tres niveles:
 *
 * <ul>
 *   <li><b>correcto</b>: el titular conocido se devuelve; la verificacion confirmada de ESE correo pasa;
 *   <li><b>limite</b>: un {@code usuarioId} que identidad no conoce no aparece en el mapa;
 *   <li><b>invalido</b>: identidad caida ({@link #caer()}) responde {@code AP-CU01-13}; una verificacion inexistente,
 *       sin confirmar o de otro correo, {@code AP-CU01-09}.
 * </ul>
 *
 * <p>No es identidad: lo que se verifica contra este doble queda pendiente de verificarse contra el servicio real (lo
 * declara el reporte). Datos sinteticos.
 */
final class TitularesEnMemoria implements TitularesDeIdentidad, CorreoConfirmado {

    private final Map<UUID, Titular> titulares = new HashMap<>();
    private final Map<UUID, String> correosConfirmados = new HashMap<>();
    private final List<Collection<UUID>> pedidos = new ArrayList<>();
    private boolean caido;

    UUID conocido(UUID usuarioId, String nombres, String apellidos) {
        titulares.put(
                usuarioId,
                new Titular(usuarioId, nombres, apellidos, "+5917000" + (1000 + titulares.size()), null));
        return usuarioId;
    }

    UUID conocido(UUID usuarioId, String nombres, String apellidos, String correo) {
        titulares.put(usuarioId, new Titular(usuarioId, nombres, apellidos, "+59170001234", correo));
        return usuarioId;
    }

    /** Una verificacion de correo que identidad dio por CONFIRMADA para ese correo. */
    UUID confirmado(String correo) {
        UUID id = UUID.randomUUID();
        correosConfirmados.put(id, correo);
        return id;
    }

    void caer() {
        caido = true;
    }

    void levantar() {
        caido = false;
    }

    List<Collection<UUID>> pedidos() {
        return pedidos;
    }

    @Override
    public Map<UUID, Titular> de(Collection<UUID> usuarioIds) {
        pedidos.add(List.copyOf(usuarioIds));
        if (caido) {
            throw noDisponible();
        }
        Map<UUID, Titular> salida = new LinkedHashMap<>();
        usuarioIds.forEach(id -> {
            if (titulares.containsKey(id)) {
                salida.put(id, titulares.get(id));
            }
        });
        return salida;
    }

    @Override
    public void comprobar(UUID verificacionId, String correo) {
        if (caido) {
            throw noDisponible();
        }
        if (!correo.equals(correosConfirmados.get(verificacionId))) {
            throw new ErrorDeNegocio(CodigoError.de(1, 9), "La verificacion no corresponde al correo indicado.");
        }
    }

    private static ErrorDeNegocio noDisponible() {
        return new ErrorDeNegocio(CodigoError.de(1, 13), "identidad no disponible (doble)");
    }
}
