/** Lo que decide una segunda persona: cambiar al administrador (CU-68), activar un proveedor (CU-99) y correr a mano (CU-123). */
export const ERRORES_DE_DOS_PERSONAS: Readonly<Record<string, string>> = {
  'AP-CU68-12': 'Esa persona ya es la administradora del grupo: no hay nada que sustituir.',
  'AP-CU68-13': 'Quien decide la sustitución no puede ser quien queda como administrador. Lo tiene que resolver otra persona.',
  'AP-CU68-18': 'Lo pediste vos: lo decide otra persona.',
  'AP-CU68-19': 'Ese pedido ya se resolvió, o el grupo ya tiene otro administrador. Actualizá la lista.',
  'AP-CU99-08': 'Lo diste de alta vos: lo decide otra persona.',
  'AP-CU99-09': 'Ese proveedor ya no espera una decisión. Actualizá la lista.',
  'AP-CU123-05': 'Lo pediste vos: lo decide otra persona.',
  'AP-CU123-06': 'Ese trabajo ya no espera una decisión. Actualizá la lista.',
}
