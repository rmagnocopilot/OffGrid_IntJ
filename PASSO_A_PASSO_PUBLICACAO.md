# Passo a passo — publicar o OffGrid_IntJ pela primeira vez

## Parte 1 — criar o repositório

1. Entre no GitHub com a conta `rmagnocopilot`.
2. Clique em **+ → New repository**.
3. Em **Repository name**, escreva `OffGrid_IntJ`.
4. Escolha **Public**.
5. Não marque README, `.gitignore` ou licença.
6. Clique em **Create repository**.

## Parte 2 — enviar os arquivos

### Usando GitHub Desktop

1. Extraia o ZIP deste projeto.
2. Abra o GitHub Desktop.
3. Clique em **File → Add local repository**.
4. Selecione a pasta `OffGrid_IntJ`.
5. Caso ainda não seja um repositório, use **Create a repository** nessa pasta.
6. Faça o commit com a mensagem `Primeira versão do OffGrid IntJ`.
7. Clique em **Publish repository** e confirme o nome `OffGrid_IntJ`.

### Usando apenas o site

1. Na página vazia do repositório, clique em **uploading an existing file**.
2. Arraste todo o conteúdo interno da pasta `OffGrid_IntJ`.
3. Confirme o commit na branch `main`.

## Parte 3 — confirmar a compilação

Após o primeiro envio, o workflow **Verificar plugin** será executado automaticamente.

1. Abra a aba **Actions**.
2. Selecione **Verificar plugin**.
3. Abra a execução mais recente.
4. Aguarde todas as etapas ficarem verdes.
5. Só continue se o resultado final for **Success**.

Esse workflow valida a estrutura, configura Java 21 e Gradle 9, executa os testes e gera um ZIP temporário do plugin.

## Parte 4 — publicar o runtime local

O plugin precisa do `llama-server.exe`. O workflow baixa os binários oficiais do `llama.cpp` e os republica no seu GitHub.

1. Abra a aba **Actions**.
2. Selecione **Publicar runtime llama.cpp**.
3. Clique em **Run workflow** no lado direito.
4. Confirme a branch `main`.
5. Clique no botão verde **Run workflow**.
6. Aguarde a execução ficar verde.
7. Volte à página inicial e abra **Releases**.
8. Confirme que existe o Release `runtime-v1` com:
   - `llama-runtime-windows-x64-cpu.zip`
   - `llama-runtime-windows-x64-vulkan.zip`
   - `runtime-manifest.json`

## Parte 5 — testar e publicar o plugin

1. Na aba **Actions**, selecione **Publicar plugin do IntelliJ**.
2. Clique em **Run workflow**.
3. Confirme a branch `main`.
4. Clique no botão verde **Run workflow**.
5. Aguarde a execução ficar verde.
6. Abra **Releases**.
7. Confirme que existe **OffGrid IntJ 1.0.0**.
8. Em **Assets**, confirme que há um arquivo ZIP do plugin.

## Parte 6 — instalar no computador da empresa

1. No computador da empresa, abra o Release **OffGrid IntJ 1.0.0**.
2. Baixe o arquivo ZIP do plugin em **Assets**.
3. Não descompacte.
4. Abra o IntelliJ IDEA.
5. Entre em **File → Settings → Plugins**.
6. Clique na engrenagem.
7. Escolha **Install Plugin from Disk...**.
8. Selecione o ZIP baixado.
9. Confirme e reinicie o IntelliJ.

## Parte 7 — configurar

1. Abra **File → Settings → Tools → OffGrid IntJ**.
2. Use:
   - Backend: `auto`
   - Contexto: `4096`
   - Máximo de tokens: `1024`
   - Temperatura: `0.2`
   - Incluir arquivo ativo: marcado
3. Clique em **Apply** e **OK**.

## Parte 8 — baixar o modelo 7B

1. Abra **Tools → Abrir OffGrid IntJ**.
2. Clique em **Modelos**.
3. Selecione `Qwen2.5-Coder-7B-Instruct Q4_K_M`.
4. Aguarde o download de aproximadamente 4,7 GB.
5. O plugin juntará as partes e verificará o SHA-256 automaticamente.

## Parte 9 — testar

### Chat

Selecione `Chat — somente resposta` e envie:

```text
Explique a classe Java atualmente aberta e indique possíveis melhorias.
```

### Agente

Use primeiro um projeto de teste. Selecione `Agente — altera arquivos` e envie:

```text
Pesquise este projeto, localize o README.md e adicione uma seção chamada Teste do Agente. Não altere node_modules, .idea, target ou build.
```

Depois clique em **Desfazer agente** para validar o backup.
