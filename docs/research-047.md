# Gimnasio sin dependencia de la hoja

## Decisiones para 0.4.7

El recorrido prioritario es abrir la sesión, encontrar un ejercicio o crearlo y anotar una serie sin cambiar de app. La hoja sigue recibiendo las filas que reconoce. SQLite guarda la sesión completa. El nombre de un ejercicio funciona como clave de historial. Por eso se puede editar su configuración después de crearlo y se conserva el nombre.

Se revisaron funciones documentadas de diez aplicaciones y opiniones públicas, sin instalar aplicaciones de terceros ni abrir cuentas. Esta comparación cualitativa sirve para priorizar funciones. No mide popularidad, velocidad real ni satisfacción de toda la base de usuarios. Para esta revisión bastaron fuentes primarias y el emulador de Android con Gym Tracker. Una comparación cronometrada de apps requeriría versiones y dispositivos equivalentes, ejercicios idénticos, datos de prueba y varios intentos. Un agente adicional no resolvería la falta de esas mediciones.

## Qué aporta cada aplicación

| Aplicación | Función observada | Decisión para Gym Tracker |
| --- | --- | --- |
| [Hevy](https://www.hevyapp.com/features/track-exercises/) | Valores anteriores por serie | Mantener el contexto de peso y repeticiones dentro del teclado. |
| [Strong](https://help.strongapp.io/article/134-adding-notes) | Notas de ejercicio y [alta de movimientos](https://help.strongapp.io/article/97-create-custom-exercises) | Añadir nota fija y alta directa desde la búsqueda sin abandonar la sesión. |
| [FitNotes](https://www.fitnotesapp.com/exercises/) | Catálogo personal con categorías y [seguimiento](https://www.fitnotesapp.com/progress_tracking/) | Usar una misma ficha en el catálogo, los planes, el registro y el progreso. |
| [JEFIT](https://www.jefit.com/features/custom-exercises) | Ejercicios propios con músculos e instrucciones | Pedir músculo principal y ofrecer una ilustración seleccionable. Equipo y músculos secundarios quedan para una ampliación. |
| [Boostcamp](https://www.boostcamp.app/features/program-builder) | Construcción de programas por fases | Permitir editar días y reutilizar una plantilla con una copia propia. Posponer ciclos hasta tener historial de versiones del plan. |
| [Lyfta](https://www.lyfta.app/usage/exercise-log) | Registro organizado por ejercicio | Mantener cada serie visible y vincularla al nombre original, aunque cambie el idioma. |
| [StrengthLog](https://help.strengthlog.com/help-article/retrieve-from-training-log/) | Recuperación de cargas previas | Conservar el valor de referencia para ejercicios personales en sesiones futuras. |
| [Alpha Progression](https://alphaprogression.com/en/fact-sheet) | Recomendaciones de carga y repeticiones | Dejar el incremento del ejercicio en manos del usuario. Cero permite repetir la carga. |
| [Hardy](https://hardy.app/workout-planner) | Reglas de progresión programables | Antes de automatizar, probar incrementos sencillos con objetivos mínimos y máximos. |
| [Liftosaur](https://www.liftosaur.com/features/import-export) | Portabilidad y recuperación | Incluir movimientos, notas y series locales en las copias y comprobar el recorrido de vuelta. |

## Opiniones y alcance

Las [notas para ajustes de máquinas](https://www.reddit.com/r/Hevy/comments/1x509fz/pinned_notes_are_here_yes_finally/) y [las variantes de ejercicios](https://www.reddit.com/r/Hevy/comments/1k61a2q) motivan conservar una nota corta por ejercicio. Para cambiar el agarre sin dividir el historial basta con editar la nota. Para comparar dos máquinas se pueden crear nombres distintos.

Las conversaciones sobre [interrupciones al registrar series](https://www.reddit.com/r/workout/comments/1ydwuiw/do_you_log_your_workouts_what_app_do_you_use/) y [personalización](https://www.reddit.com/r/personaltraining/comments/1arks1u) apuntan a que el registro debe funcionar sin preparar una rutina. La sesión libre abre el catálogo y el buscador reutiliza el texto al crear un ejercicio. El selector de descanso respeta la preferencia global.

Un [informe de sesión perdida](https://www.reddit.com/r/strongapp/comments/1r5afvv) sirve para diseñar pruebas de recuperación. Se probó cerrar el proceso, volver a abrir el historial y verificar la serie en Progreso. Un mensaje de foro describe una experiencia individual y no establece una tasa de fallos.

## Límites de los datos

- Cada registro queda en SQLite en la misma transacción que el índice de progreso. En una sesión mixta, el título, los eventos y la hora de comienzo pertenecen a la sesión completa. Cada fila que ya se podía publicar mantiene el protocolo de recibos de la hoja. Las series personales quedan en la app y sus copias.
- Las modificaciones locales también entran en el JSON y la copia completa de SQLite. La copia de Drive depende de la cuenta, de activar esa opción y de que el ciclo de sincronización se complete. Una hoja por sí sola no reconstruye todos los metadatos.
- Se preservan los nombres y la zona horaria de los datos existentes. Conviene introducir identificadores independientes del nombre antes de permitir renombrar ejercicios, combinar catálogos o migrar un ejercicio personal a la hoja. Si se añade manualmente el mismo nombre en ambos catálogos, la app detiene la sincronización para evitar mezclarlos.
- La verificación de Health Connect es manual y consulta únicamente el origen de esta app en los últimos 30 días. La escritura usa el mismo identificador por fecha con versión creciente. Un envío repetido reemplaza el registro de ese día. Los registros de otras apps no se consolidan. El envío de historial requiere confirmación y excluye días ambiguos. [Escritura de datos](https://developer.android.com/health-and-fitness/health-connect/write-data) y [sincronización](https://developer.android.com/health-and-fitness/health-connect/sync-data).
- Si faltan datos en el teléfono, comprobar origen, intervalo, permiso y [borrado automático en Android](https://support.google.com/android/answer/12201232). La fecha del último envío indica que el proveedor aceptó un lote en ese momento. La comprobación posterior compara fechas y pesos y no importa registros de otras fuentes.

## Alternativa visual

Se reserva la rama `design/astryx` para comparar los mismos recorridos con una adaptación nativa del tema Neutral. La [distribución de Astryx](https://github.com/meta/astryx/wiki/Distribution) utiliza React y StyleX. La comparación se centra en jerarquía, color, radios, botones y navegación. Se mantiene Compose para que un cambio de motor no distorsione la comparación. [Presentación de Meta](https://engineering.fb.com/2026/12/28/open-source/astryx-building-a-design-system-with-the-community/).
