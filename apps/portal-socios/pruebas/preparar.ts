import { beforeEach, expect } from 'vitest'
import * as matchers from 'vitest-axe/matchers'

expect.extend(matchers)

// Los archivos de prueba comparten la pestaña: ninguna empieza con lo que otra dejó escrito.
beforeEach(() => sessionStorage.clear())
