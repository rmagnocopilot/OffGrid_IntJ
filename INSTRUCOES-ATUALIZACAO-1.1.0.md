# Atualização OffGrid IntJ 1.1.0

Esta atualização deve ser copiada por cima do repositório existente `OffGrid_IntJ`.

## Requisitos preservados

- IntelliJ IDEA 2024.1, build 241, ou posterior.
- Java 17.
- Modelos 3B e 7B já publicados no Release `models-v1`.
- Runtime Windows já publicado no Release `runtime-v1`.

Os modelos e o runtime não precisam ser republicados.

## Backup

Antes de copiar, faça uma cópia da pasta do repositório.

## Aplicação

1. Extraia o ZIP.
2. Abra a pasta `OffGrid_IntJ-update-v1.1.0`.
3. Copie todo o conteúdo interno para a raiz do repositório `OffGrid_IntJ`.
4. Confirme a substituição e a mesclagem das pastas.
5. Abra PowerShell na raiz do repositório.
6. Execute:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\apply-v1.1-update.ps1
```

## Validação

```powershell
python scripts/preflight.py
gradle clean test buildPlugin
```

O GitHub Actions também executará essas etapas usando Java 17 e IntelliJ 2024.1.

## Publicação

No GitHub Desktop, use o commit:

```text
Adiciona gerenciamento de modelos, hardware e revisão visual
```

Depois faça `Push origin`.

No GitHub, aguarde o workflow **Verificar plugin** ficar verde. Em seguida execute **Publicar plugin do IntelliJ**.

A Release será criada como:

```text
plugin-v1.1.0
OffGrid IntJ 1.1.0
```

## Testes na empresa

1. Instale o ZIP do plugin 1.1.0 por **Install Plugin from Disk...**.
2. Abra o painel OffGrid IntJ.
3. Selecione o Qwen 3B no topo do chat.
4. Confirme modelo, backend, RAM e VRAM no painel.
5. Teste Chat → Agente → Chat → Agente.
6. No agente, confirme que o diff abre antes de salvar no modo `ask`.
7. Selecione o Qwen 7B e confirme redução de GPU Layers ou fallback para CPU.
8. Use **OffGrid IntJ: Mostrar Diagnóstico de RAM e VRAM** para copiar o relatório.

A consulta real de VRAM e o fallback na RTX A1000 devem ser confirmados no Windows corporativo.
