package bo.aportaya.auditoria.dominio;

/** Para quien se decide si un valor se muestra (ADR-098). Los nombres son los de {@code ck_indicador_visible_publico}. */
public enum Publico {
    /** Los cargos que ya ven cada movimiento en el libro contable: ocultarles el total no protege a nadie. */
    LIBRO,
    /** Los demas. */
    AREAS
}
