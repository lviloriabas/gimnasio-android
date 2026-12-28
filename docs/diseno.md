# Registro de entrenamiento en Android

## Decisión de diseño

La pregunta que resuelve la pantalla es «¿Con qué carga y cuántas repeticiones terminaste esta serie?». Para evitar lecturas repetitivas se muestra el ejercicio, la serie actual, el rango objetivo y los números en kilogramos y repeticiones. La referencia anterior se distingue de los valores editables. Nada cuenta como completado hasta tocar **Guardar serie**.

Esta comparación cualitativa de aplicaciones populares usa documentación y capturas de sus autores. No establece un orden de ventas, una clasificación por descargas ni una ventaja medida con usuarios.

| Referencia | Observación | Decisión para Gimnasio |
| --- | --- | --- |
| [Hevy](https://www.hevyapp.com/features/track-exercises/) | Permite ver lo realizado en la sesión anterior por serie. | Comparar la serie actual con la del mismo índice. |
| [FitNotes](https://www.fitnotesapp.com/workout_tracking/) | Precarga valores y ofrece teclado y ajustes por pasos. | Reutilizar la carga, reemplazar al teclear y ajustar por el salto del equipo. |
| [Strong](https://help.strongapp.io/article/231-rest-timer) | Inicia el descanso al completar una serie. | Cuenta atrás basada en la hora de la serie, desactivable desde Ajustes. |
| [Boostcamp](https://www.boostcamp.app/) | Muestra desempeño anterior, objetivo y descanso durante el registro. | Mantener estos datos junto al teclado y dejar el detalle en el botón de información. |
| [Buckwheat](https://github.com/danilkinkin/buckwheat/tree/master/screenshots/en) | Combina cifras grandes, teclado redondeado y controles secundarios compactos. | Hacer que se pueda registrar sin abrir el teclado del sistema. |

### Interacción

1. Tocar el ejercicio muestra su detalle antes de empezar o el registro durante la sesión.
2. Si los datos coinciden, basta tocar **Guardar serie**. La primera cifra escrita reemplaza la sugerencia. Tocar el otro dato cambia el foco. El indicador de foco combina subrayado y color.
3. Los botones de suma y resta usan el salto del ejercicio para kg y una unidad para repeticiones. El separador decimal se reserva para kg. En ejercicios asistidos la carga se identifica como asistencia.
4. Tocar una serie previa permite corregirla conservando la hora. El cronómetro de sesión permanece activo si se deshabilita el descanso.
5. Finalizar confirma las series reales. El entrenamiento incompleto se conserva al salir. El pie de sesión permite volver al listado y terminar sin pasar por todos los ejercicios.

La aplicación emplea [Material 3 y criterios de Material 3 Expressive](https://developer.android.com/develop/ui/compose/designsystems/material3), con colores dinámicos opcionales, superficies tonales, jerarquía tipográfica, formas que responden al toque y transiciones. La referencia de tamaño táctil es [48 dp de Android](https://developer.android.com/guide/topics/ui/accessibility/apps). El dibujo usa 159 trazados vectoriales adaptados de [react-native-body-highlighter](https://github.com/HichamELBSI/react-native-body-highlighter), con licencia MIT incluida. Los deltoides laterales se aproximan con ambas vistas del hombro. La participación muscular se basa en la pestaña Ejercicios. Es una representación orientativa.

## Peso corporal y Health Connect

Se usa [Health Connect para Android](https://developer.android.com/health-and-fitness/health-connect/get-started), integrado en Android 14 y posteriores. En Android 9 a 13 se requiere un proveedor compatible instalado. Depende de la disponibilidad en el dispositivo. La [versión estable del cliente](https://developer.android.com/jetpack/androidx/releases/health-connect) empleada es 1.1.0.

La opción comienza apagada. Solo solicita WRITE_WEIGHT para los nuevos pesajes introducidos a mano. Se envía un [WeightRecord](https://developer.android.com/reference/kotlin/androidx/health/connect/client/records/WeightRecord) con masa, instante y zona. Se usa [identificador de cliente y versión](https://developer.android.com/health-and-fitness/health-connect/write-data) para que un reintento de la misma medición no genere otra. Este mecanismo no deduplica mediciones procedentes de otras aplicaciones. No se importan registros de básculas, no se leen datos de Health Connect ni se vuelca allí la historia de Sheets.

La cola sanitaria se gestiona aparte. Una denegación, una revocación o un proveedor no disponible no bloquean SQLite, Excel ni Sheets. Desactivar la opción cancela sus pendientes locales. Los datos ya enviados se gestionan en Health Connect. Una distribución pública en Play requeriría las declaraciones de uso de datos de salud y la política de privacidad correspondiente.

## Reglas para extender la interfaz

- La pantalla Entrenar muestra el día y la lista sin números de orden. Las series previstas y el rango de repeticiones tienen líneas y unidades independientes. El usuario decide por dónde empezar.
- Elegir un ejercicio o una rutina abre un panel desde abajo. El catálogo comparte búsqueda y altura entre Entrenar y Progreso. Los detalles se pliegan para dejar visible el teclado. La acción de guardar permanece junto al pulgar.
- El peso reserva una posición decimal incluso para enteros. La edición acepta una cifra decimal y usa coma en pantalla. Los campos se mantienen alineados. Los cálculos y el Excel conservan los valores históricos sin redondearlos.
- El interruptor Mostrar descanso inicia apagado. Oculta la duración sugerida y el contador durante el registro. No afecta al tiempo total ni a las horas de las series.
- El icono combina una pesa rusa con una marca de verificación en negativo. La misma silueta funciona en el [icono adaptativo y en el modo temático de Android](https://developer.android.com/develop/ui/views/launch/icon_design_adaptive).
