package bo.aportaya.conversaciones.dominio.puertos;

import java.util.UUID;

/**
 * Como se ve una persona en el chat: nombre de pila e inicial del apellido (ambiguedad C7). El dato es de
 * identidad; mientras no haya contrato, el lote L1 usa un doble declarado y muestra «Cliente» cuando no lo sabe.
 * Nunca devuelve telefono, correo ni documento (regla 90.1.8).
 */
public interface NombresVisibles {

    String nombreVisible(UUID usuarioId);
}
