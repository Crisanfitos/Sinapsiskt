# SinapsisKt

SinapsisKt es una aplicación para Android diseñada para grabar o importar audios médicos (como clases, ponencias o consultas) y transformarlos en apuntes estructurados, detallados y de alto valor académico. 

La intención principal de la app es facilitar el estudio y la retención de información médica compleja, automatizando la transcripción y el procesamiento inteligente de la información para generar contenido estructurado que simula un capítulo de un libro de texto médico.

## Procesamiento de Audio y Compresión

Para manejar archivos de audio extensos y optimizar la carga hacia la API de transcripción (cuyo límite es de 25 MB), SinapsisKt incluye un sistema robusto de compresión y división de audio (`AudioCompressor.kt`):

1. **Compresión Estándar (`compress`)**: Utiliza `MediaCodec` nativo de Android para decodificar el audio original y volver a codificarlo (resampling) a **Mono, 16 kHz y 32 kbps en formato AAC**, reduciendo drásticamente el tamaño del archivo.
2. **Compresión Rápida (`compressFast`)**: Una alternativa más veloz que omite el resampling y transfiere los bloques PCM directamente al codificador AAC.
3. **Compresión con Transformer (`compressWithTransformer`)**: Aprovecha las APIs nativas de Media3 Transformer y `SonicAudioProcessor` para forzar la transcodificación de manera eficiente.
4. **División de Audio (`split`)**: Si el archivo sigue siendo demasiado grande, se divide en segmentos de 10 minutos (600 segundos) copiando directamente con `MediaExtractor` y `MediaMuxer` sin necesidad de recodificar.

## Transcripción

El proceso de transcripción (`TranscriptionService.kt`) se comunica directamente con la API de OpenAI y está diseñado para ser resiliente:

* **Modelo utilizado:** El sistema intenta utilizar secuencialmente los modelos `"whisper-1"`, `"gpt-4o-transcribe"`, y `"gpt-4o-mini-transcribe"` como respaldo en caso de fallos. El idioma se fuerza a español (`"es"`).
* **Formatos de audio admitidos:**
  * `mp3`, `mpga`, `mpeg` (`audio/mpeg`)
  * `mp4`, `m4a` (`audio/mp4`)
  * `wav` (`audio/wav`)
  * `ogg` (`audio/ogg`)
  * `webm` (`audio/webm`)
  * `flac` (`audio/flac`)

## Generación de Apuntes (Prompt Structure)

La magia académica de SinapsisKt reside en el `NotesService.kt`. Utiliza el modelo **`gpt-4o`** de OpenAI, con una temperatura baja (0.3) para asegurar la máxima fidelidad y precisión médica. La generación opera en 3 fases secuenciales:

### Fase 1: Anotaciones del Revisor
* **Propósito:** Actuar como un revisor académico.
* **Proceso:** Identifica términos técnicos, siglas y fármacos. Rellena huecos contextuales basándose en conocimiento médico estándar y explica conceptos. No se resume ni se excluye información; se marcan las dudas para revisión humana.

### Fase 2: Transcripción Mejorada
* **Propósito:** Fusionar la transcripción en crudo con el contexto médico.
* **Proceso:** Usa la transcripción original más las anotaciones de la Fase 1 para redactar una explicación distendida y educativa. El objetivo es que se lea como una clase magistral y debe ser igual o más largo que la transcripción original (sin resumes).

### Fase 3: Documento Final Estructurado
* **Propósito:** Generar el material de estudio definitivo.
* **Proceso:** Detecta el eje central de toda la transcripción y usa Markdown estricto para estructurar el resultado.
* **Estructura Requerida:**
  * `# Título Principal (Eje Central)`
  * `## Introducción y Contexto Clínico`
  * `## Desarrollo Estructurado` (con tablas de comparativas, dosis, clasificaciones, etc.)
  * `## Conceptos Clave Detallados`
  * `## Glosario y Observaciones` (incluye términos y notas pendientes de revisión)

---

**Nota:** Este archivo README fue autogenerado analizando el funcionamiento y la base de código de la app para asegurar la precisión sobre su arquitectura médica interna.
