# Validação local — OffGrid IntJ 1.1.0

## Estrutura e configuração

```powershell
python scripts/preflight.py
```

Confirma:

- plugin 1.1.0;
- IntelliJ build mínimo 241;
- Java 17;
- manifests dos modelos;
- plugin.xml e ícones;
- proteção de pastas;
- fontes de RAM/VRAM, sessões, contexto e revisão.

## Testes e build

```powershell
gradle clean test buildPlugin
```

O comando precisa terminar sem falhas e criar um ZIP em `build/distributions`.

## Teste manual no Windows

1. Instale o ZIP em um IntelliJ 2024.1.
2. Abra o painel OffGrid IntJ.
3. Selecione o Qwen 3B no dropdown.
4. Confira o status `carregado`, backend e GPU Layers.
5. Abra **Diagnóstico** e confira RAM, PID e VRAM.
6. Teste sessões e contexto fixado.
7. Execute um agente simples no modo `ask`.
8. Abra o diff e teste rejeitar sem salvar.
9. Repita e aceite; depois teste desfazer.
10. Selecione o 7B e confirme tentativa parcial/fallback CPU.

A consulta real de VRAM e o comportamento da RTX A1000 só podem ser confirmados no computador Windows com o driver instalado.
