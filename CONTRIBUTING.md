# Colaborar en Finanzas Local

1. Crear una rama por corrección o función y describir en el pull request el
   comportamiento, la evidencia de prueba y los riesgos restantes.
2. Antes de cambiar reglas de dinero, leer `CLAUDE.md` y `docs/02`–`docs/05`.
   Mantener separadas las decisiones del usuario, la evidencia sanitizada y los
   valores derivados. No confirmar operaciones ambiguas automáticamente.
3. Añadir casos sintéticos que cubran el cambio. No pegar SMS reales, nombres,
   cuentas, teléfonos, claves, respaldos ni salidas privadas del dispositivo.
4. Ejecutar las pruebas y controles indicados en el README. Las pruebas del
   teléfono requieren autorización del propietario y usan el paquete de prueba
   aislado; anotar cuando una verificación no se haya realizado.
5. Revisar `git status` y `git diff --cached` antes de crear un commit. Los
   archivos locales originales y los resultados de compilación deben quedar
   fuera del repositorio.

No hay proceso de publicación ni licencia pública definidos. Coordinar ambos
con el propietario antes de distribuir la app o hacer público el repositorio.
