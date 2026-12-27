package bo.aportaya.auditoria.dominio;

/** Para quien se arma el tablero (ADR-098): quien ya ve el libro contable, o las demas areas. */
public enum Publico {
    /** Los cargos que ya ven cada movimiento en el libro contable: ocultarles el total no protege a nadie. */
    LIBRO,
    /** Los demas. */
    AREAS
}
