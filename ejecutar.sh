#!/bin/sh
# Compila y ejecuta los 4 escenarios. Uso: ./ejecutar.sh   (opcional: ./ejecutar.sh dt=0.1 demandaDiaria=90)
mkdir -p bin salida evidencia
javac -d bin src/restaurant/*.java || exit 1
java -cp bin restaurant.Main config/base.properties config/e1_demanda110.properties \
     config/e2_objetivo120.properties config/e3_entrega1.properties "$@" | tee evidencia/ejecucion_consola.txt
