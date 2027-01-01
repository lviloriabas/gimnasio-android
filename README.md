# Gym Tracker para Android

Registra tus entrenamientos y consulta tu progreso sin conexi贸n ni cuenta. Compatible con Android 9 y versiones posteriores.

| Elige tu rutina | Registra una serie | Consulta el historial | Revisa el progreso |
| :---: | :---: | :---: | :---: |
| <img src="docs/capturas/entrenar.png" width="240" alt="Rutina Torso A con ejercicios, series y repeticiones"> | <img src="docs/capturas/serie.png" width="240" alt="Elevaciones laterales con 8 kg y 12 repeticiones"> | <img src="docs/capturas/historial.png" width="240" alt="Historial semanal con el mapa muscular y las series equivalentes por grupo"> | <img src="docs/capturas/progreso.png" width="240" alt="Mapa muscular con tres series de deltoides laterales"> |

## Tu primera sesi贸n

1. En **Entrenar**, toca el nombre de la rutina para elegir un plan o un entrenamiento libre. Pulsa **Empezar sesi贸n**.
2. Abre un ejercicio, introduce el peso y las repeticiones y pulsa **Guardar serie**. Toca **kg** o **lb** para cambiar de unidad.
3. Pulsa **Finalizar** y confirma con **Guardar**. Solo se guardan los ejercicios que tengan series registradas.

En **Historial** puedes corregir sesiones y consultar el mapa semanal. Cuantas m醩 series equivalentes acumula un m鷖culo, m醩 intenso es su color. Se incluyen los aportes parciales y se excluyen los calentamientos. En **Progreso** puedes comparar ejercicios y ver qu茅 m煤sculos trabajaste cada semana. En **Peso** puedes registrar tu peso corporal.

## Actualizaciones

En **Ajustes**, consulta la versi贸n instalada o pulsa **Buscar actualizaciones**. Si hay una versi贸n nueva en [GitHub Releases](https://github.com/lviloriabas/gimnasio-android/releases), toca **Descargar APK** y abre el archivo para instalarla.

## Copias de seguridad

En **Ajustes**, abre **Copias y archivos** para exportar o restaurar tus datos en JSON o SQLite. Guarda las copias en un lugar privado porque contienen datos sin cifrar.

## Desarrollo

Con JDK 21, Android SDK 36 y Build Tools 36.0.0, ejecuta las pruebas, lint y la compilaci贸n en PowerShell.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

[Dise帽o](docs/design.md) y [c谩lculos de progreso](docs/routine-progress.md).

Las [ilustraciones](docs/design.md#biblioteca-de-dibujos) incluyen adaptaciones de [Open Exercise Art](https://github.com/AlexMollard/Open-Exercise-Art) de Alex Mollard y cinco dise帽os propios, bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
