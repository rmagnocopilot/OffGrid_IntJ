# OffGrid IntJ

Assistente de programação local para IntelliJ IDEA com modelos GGUF, chat e modo agente.

O plugin usa os mesmos modelos 3B e 7B já publicados no repositório `rmagnocopilot/offgrid`. A máquina corporativa baixa tudo pelo GitHub; não precisa acessar o Hugging Face.

## Recursos

- Chat local para Java, Spring, Angular, TypeScript, HTML e outras linguagens.
- Modo agente com pesquisa e alteração de vários arquivos.
- Consulta somente leitura a `node_modules`.
- Consulta às fontes anexadas de bibliotecas Maven e Gradle.
- Backup antes das alterações e comando para desfazer.
- Bloqueio de escrita em `.git`, `.idea`, `node_modules`, `target`, `build`, `out` e `.gradle`.
- Modelo recomendado: Qwen2.5-Coder-7B-Instruct Q4_K_M.

## Requisitos

- Windows x64.
- IntelliJ IDEA 2024.3 ou mais recente.
- Aproximadamente 8 GB de espaço livre para o modelo 7B e arquivos temporários.
- 12–16 GB de RAM livre recomendada para o 7B com contexto 4096.

## Instalação

1. Abra **Releases** neste repositório.
2. Baixe o ZIP da versão mais recente do plugin.
3. No IntelliJ, abra **Settings → Plugins**.
4. Clique na engrenagem e escolha **Install Plugin from Disk...**.
5. Selecione o ZIP sem descompactá-lo.
6. Reinicie o IntelliJ.

## Configuração recomendada

Em **Settings → Tools → OffGrid IntJ**:

- Backend: `auto`
- Contexto: `4096`
- Máximo de tokens: `1024`
- Temperatura: `0.2`
- Incluir arquivo ativo: marcado

## Primeiro uso

1. Abra **Tools → Abrir OffGrid IntJ**.
2. Clique em **Modelos**.
3. Escolha **Qwen2.5-Coder-7B-Instruct Q4_K_M**.
4. Aguarde o download e a validação.
5. Use **Chat** para perguntas e **Agente** para alterar arquivos.

## Privacidade

A inferência ocorre localmente com `llama.cpp`. A rede é usada apenas para baixar o runtime e o modelo pelo GitHub Releases.

## Licenças

- Código do plugin: MIT.
- Qwen 7B: Apache-2.0.
- Qwen 3B: Qwen Research License, somente pesquisa/não comercial sem licença separada.
- Runtime: llama.cpp, conforme licença do projeto original.

Consulte `LICENSE`, `NOTICE` e `MODEL_LICENSES.md`.
