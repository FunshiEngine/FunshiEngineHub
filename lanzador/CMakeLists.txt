cmake_minimum_required(VERSION 3.20)
project(FunshiHubLanzador LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if(MSVC)
  add_compile_options(/W4 /utf-8 /permissive-)
  add_compile_definitions(UNICODE _UNICODE NOMINMAX WIN32_LEAN_AND_MEAN)
else()
  add_compile_options(-Wall -Wextra -Wpedantic)
endif()

# Logica comun: raiz del Hub, hub.json, eleccion de version y armado del entorno.
add_library(lanzador_nucleo STATIC
  src/Json.cpp
  src/Hub.cpp
  src/Plataforma.cpp
)
target_include_directories(lanzador_nucleo PUBLIC src)

# Un ejecutable por herramienta. Se instalan en <HUB>/bin y abren la pieza de la
# version activa (o la que pida el .fnep).
function(funshi_lanzador nombre herramienta)
  add_executable(${nombre} src/main.cpp)
  target_compile_definitions(${nombre} PRIVATE FUNSHI_HERRAMIENTA="${herramienta}")
  target_link_libraries(${nombre} PRIVATE lanzador_nucleo)
  if(MINGW)
    target_link_options(${nombre} PRIVATE -municode)
  endif()
  if(WIN32 AND (herramienta STREQUAL "engine" OR herramienta STREQUAL "ai"))
    # El motor y FunshiEngineAI son apps de ventana: sin consola al abrirlas con doble clic.
    set_target_properties(${nombre} PROPERTIES WIN32_EXECUTABLE ON)
    target_compile_definitions(${nombre} PRIVATE FUNSHI_LANZADOR_VENTANA=1)
  endif()
  install(TARGETS ${nombre} RUNTIME DESTINATION .)
endfunction()

funshi_lanzador(FunshiEngine engine)
funshi_lanzador(FunshiEngineAI ai)
funshi_lanzador(FunshiCLI cli)
funshi_lanzador(FunshiMCP mcp)

include(CTest)
if(BUILD_TESTING)
  add_executable(pruebas_lanzador pruebas/pruebas.cpp)
  target_link_libraries(pruebas_lanzador PRIVATE lanzador_nucleo)
  target_compile_definitions(pruebas_lanzador PRIVATE
    FUNSHI_LANZADOR_CLI="$<TARGET_FILE:FunshiCLI>"
    FUNSHI_LANZADOR_AI="$<TARGET_FILE:FunshiEngineAI>"
    FUNSHI_LANZADOR_MOTOR="$<TARGET_FILE:FunshiEngine>")
  add_dependencies(pruebas_lanzador FunshiCLI FunshiEngineAI FunshiEngine)
  add_test(NAME lanzador COMMAND pruebas_lanzador)
endif()
