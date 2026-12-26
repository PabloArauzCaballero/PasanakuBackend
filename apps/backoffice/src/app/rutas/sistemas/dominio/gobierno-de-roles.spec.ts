import { describe, expect, it } from 'vitest'
import { traducirErrorDeGobierno } from './errores-de-gobierno'
import { efectoDeGuardarRol } from './gobierno-de-roles'

describe('guardar un rol · lo que se avisa antes y lo que se explica después', () => {
  it('quitar un permiso avisa que cierra las sesiones y cuánto puede tardar; sin quitar, no', () => {
    expect(efectoDeGuardarRol(false, true)).toContain('se cierran las sesiones de quienes lo tienen')
    expect(efectoDeGuardarRol(true, true)).toContain('hasta 15 minutos')
    expect(efectoDeGuardarRol(true, false)).toBe('Incluye permisos de riesgo alto o crítico: no se aplica ahora, queda pendiente hasta que otra persona lo apruebe.')
  })

  it.each(['15', '16', '17', '18'])('AP-CU135-%s tiene su texto y nunca el del servidor', (n) => {
    const e = traducirErrorDeGobierno({ codigo: `AP-CU135-${n}`, estado: 422, mensaje: 'CRUDO' }, 'genérico')
    expect(e.mensaje).not.toMatch(/CRUDO|genérico/)
    if (n === '15') expect(e.mensaje).toContain('dar de alta a la persona en Usuarios internos')
  })
})
