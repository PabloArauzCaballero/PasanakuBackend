package bo.aportaya.identidad.dominio.puertos;

import bo.aportaya.identidad.dominio.BorradoDeDatos.Respuesta;
import java.util.Map;
import java.util.UUID;

/**
 * Lo que contestan los demas servicios sobre una persona: plata, grupos sin terminar, deudas, medidas y reclamos. La clave es
 * el nombre del servicio. Lo que no viene en la respuesta cuenta como que no se sabe, y entonces no se borra.
 */
public interface ImpedimentosDeBorrado {

    Map<String, Respuesta> consultar(UUID usuarioId);
}
