package bo.aportaya.grupos.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;

/**
 * ADR-059 (2026-12-02) · Las operaciones del orden de cobro que el producto retiro: el orden lo fija la calificacion al
 * iniciar el grupo (CU-137) y es inamovible. Responden 410 con su codigo estable y sin efecto, para que el cliente
 * distinga «ya no existe» de «fallo» y no reintente; las rutas siguen publicadas mientras la app y el portal las sueltan
 * (regla 98.1.3).
 */
final class OperacionesRetiradas {

    private OperacionesRetiradas() {}

    /** CU-60: comprometer y revelar el sorteo. */
    static OperacionRetirada sorteo() {
        return new OperacionRetirada(
                CodigoError.de(60, 13),
                "El sorteo ya no existe: el orden de cobro se fija por la calificacion al iniciar el grupo.");
    }

    /** CU-62: permutar turnos. */
    static OperacionRetirada permuta() {
        return new OperacionRetirada(
                CodigoError.de(62, 6), "El orden de cobro es inamovible: los turnos ya no se permutan.");
    }

    /** CU-64 por subasta: subastabilidad, elegibilidad y traspaso. */
    static OperacionRetirada subasta() {
        return new OperacionRetirada(
                CodigoError.de(64, 7), "El orden de cobro es inamovible: los cupos ya no se subastan.");
    }
}
