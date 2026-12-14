package bo.aportaya.auditoria.dominio;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;

/** Shared checks for the free-text fields of the platform records: present, trimmed-non-empty and bounded. */
final class Textos {

    private Textos() {}

    static void exigir(String campo, String valor, int maximo) {
        if (valor == null || valor.isBlank()) {
            throw new ErrorDeDominio("Falta " + campo);
        }
        if (valor.length() > maximo) {
            throw new ErrorDeDominio(campo + " supera " + maximo + " caracteres");
        }
    }
}
