# OffGrid IntJ 1.1.0

Assistente de programação local para IntelliJ IDEA com modelos GGUF, chat, sessões e modo agente.

> ## WINDOWS — PLATAFORMA PRINCIPAL DESTA VERSÃO
>
> O OffGrid IntJ 1.1.0 foi otimizado e validado estruturalmente para **Windows x64**, **IntelliJ IDEA 2024.1 (build 241) ou mais recente** e **Java 17**.
> O diagnóstico avançado de VRAM, o perfil adaptativo e os runtimes publicados atualmente são voltados ao Windows.

## Principais recursos

- Chat local para Java, Spring, Angular, TypeScript, HTML e outras linguagens.
- Seletor de modelo no próprio painel.
- Estados separados: não instalado, instalado, ativo e carregado na memória.
- Somente um modelo carregado por vez.
- Carregar, descarregar, remover, reinstalar e ver detalhes do modelo.
- Processo `llama-server` isolado do IntelliJ, com PID, reinício e encerramento real.
- Fallback progressivo: Vulkan → menos GPU Layers → CPU.
- Perfil de hardware salvo por máquina e modelo.
- Diagnóstico de RAM do sistema, RAM do motor e VRAM da GPU no Windows.
- Histórico de sessões: criar, abrir, buscar, renomear, duplicar, fixar, limpar e excluir.
- Contexto com arquivo atual, arquivo fixado, seleção e arquivos/pastas adicionais.
- Agente em três modos: `ask`, `readOnly` e `full`.
- Revisão nativa do IntelliJ com original em vermelho e proposta em verde.
- Aceitar, rejeitar ou desfazer alterações do agente.
- Proteção de escrita em `.git`, `.idea`, `node_modules`, `target`, `build`, `out` e `.gradle`.

## Requisitos no Windows

- Windows x64.
- IntelliJ IDEA 2024.1, build `241`, ou posterior.
- Java 17 para compilar o plugin.
- Espaço livre para o runtime e os modelos.
- Para o modelo 7B, recomenda-se 12–16 GB de RAM livre com contexto 4096.

## Linux/macOS

O plugin **não deve falhar ao ativar apenas por estar em Linux ou macOS**.

Nesses sistemas:

- a interface, as sessões, o contexto, o agente e o diagnóstico genérico de RAM permanecem disponíveis;
- o código não tenta carregar DLLs ou comandos exclusivos do Windows durante a ativação;
- a medição avançada de VRAM e o autoajuste Windows ficam indisponíveis;
- os Releases atuais do runtime contêm pacotes Windows x64;
- para executar modelos fora do Windows, configure manualmente um `llama-server` compatível em **Settings → Tools → OffGrid IntJ → Runtime manual**.

Sem um runtime manual compatível, o plugin exibirá uma mensagem amigável ao tentar carregar o modelo; a IDE não deve ser derrubada.

## Instalação

1. Abra **Releases** neste repositório.
2. Baixe o ZIP da versão mais recente do plugin.
3. No IntelliJ, abra **Settings → Plugins**.
4. Clique na engrenagem e escolha **Install Plugin from Disk...**.
5. Selecione o ZIP sem descompactá-lo.
6. Reinicie o IntelliJ.

## Configuração recomendada

Em **Settings → Tools → OffGrid IntJ**:

```text
Backend: auto
GPU Layers: auto
Ajuste adaptativo: ativado
Fallback para CPU: ativado
Monitoramento de recursos: ativado
Contexto: 4096
Máximo de tokens: 1024
Temperatura: 0.2
Aprovação do agente: ask
```

O modo `ask` prepara as alterações, abre o diff nativo e somente salva depois da aprovação.

## Fluxo dos modelos

No topo do chat, o seletor mostra estados como:

```text
Qwen 3B — carregado
Qwen 7B — instalado
```

Ao trocar o modelo:

```text
modelo anterior descarregado
→ novo modelo selecionado
→ tentativa Vulkan
→ redução progressiva de GPU Layers quando necessário
→ fallback para CPU
→ backend efetivo mostrado no painel
```

Na RTX A1000 Laptop de aproximadamente 4 GB, o Qwen 7B pode não caber integralmente na VRAM. O OffGrid tenta uma configuração parcial antes de usar CPU.

## RAM e VRAM

Use **Tools → OffGrid IntJ: Mostrar Diagnóstico de RAM e VRAM**.

O relatório inclui:

- RAM total e disponível;
- RAM do processo `llama-server`;
- PID do motor;
- GPU detectada;
- VRAM total, usada e livre quando o driver disponibilizar os dados;
- backend e GPU Layers efetivos;
- caminho do log;
- último erro amigável.

Em GPUs NVIDIA no Windows, a leitura precisa usa o utilitário do driver `nvidia-smi`. Em outros adaptadores, o plugin pode mostrar apenas nome e capacidade informada pelo Windows.

## Sessões e contexto

O painel permite:

- nova sessão;
- buscar e restaurar conversas;
- fixar sessões importantes;
- fixar a aba atual como ponto inicial;
- adicionar seleção, arquivo ou pasta ao contexto.

O histórico e o contexto ficam no armazenamento local do projeto.

## Revisão do agente

No modo padrão `ask`:

1. O agente pesquisa o projeto e prepara os arquivos.
2. Os arquivos aparecem na barra de revisão.
3. **Ver diff** abre o comparador nativo do IntelliJ.
4. O usuário escolhe **Aceitar** ou **Rejeitar**.
5. Ao aceitar, o OffGrid cria backup antes de salvar.
6. **Desfazer** restaura o último backup.

## Comandos

```text
Abrir OffGrid IntJ
OffGrid IntJ: Gerenciar Modelos
OffGrid IntJ: Reiniciar Motor
OffGrid IntJ: Liberar Modelo da Memória
OffGrid IntJ: Mostrar Diagnóstico de RAM e VRAM
OffGrid IntJ: Limpar Perfil Automático de Hardware
OffGrid IntJ: Desfazer Últimas Alterações
```

## Privacidade

A inferência ocorre localmente com `llama.cpp`. A rede é usada apenas para baixar o runtime e os modelos publicados nos GitHub Releases configurados.

## Licenças

- Código do plugin: MIT.
- Qwen 7B: Apache-2.0.
- Qwen 3B: Qwen Research License; consulte as limitações de uso.
- Runtime: llama.cpp, conforme a licença do projeto original.

Consulte `LICENSE`, `NOTICE` e `MODEL_LICENSES.md`.
