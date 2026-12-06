# de_llm-java (Java Version)

Uma IDE local semelhante ao Cursor/VS Code, com geração de código via IA executada localmente com Ollama.

## 🏗️ Arquitetura

| Camada | Tecnologia | Responsabilidade |
|--------|-----------|------------------|
| **Backend** | Java 8+ (bytecode 1.8) + Spring Boot 2.7.18 | API REST, orquestração com Ollama, execução de comandos, sistema de arquivos |
| **Desktop** | JavaFX | Interface nativa (editor, explorador, chat, terminal) — módulo `desktop/` |
| **IA** | Ollama (`qwen2.5-coder:7b`) | Inferência local de linguagem |
| **Banco** | H2 (arquivo) | Histórico de conversas |

## 📁 Estrutura

```
ide_llm/
├── src/main/java/com/ide_llm/   # Backend Spring Boot
├── src/test/java/com/ide_llm/   # Testes (JUnit 5 + Mockito)
├── desktop/                     # Módulo JavaFX (fora do build padrão)
├── Dockerfile                   # Build multi-stage (Maven 17 → JRE 17)
├── docker-compose.yml           # Orquestração do backend
└── pom.xml
```

## ✅ Recursos

- Arquitetura única: JavaFX (desktop) + Spring Boot (backend)
- Segurança: Spring Security + API Key (`X-API-KEY`) + CORS restrito + whitelist de comandos
- Portabilidade: sem caminhos fixos (usa `user.home` por padrão)
- Qualidade: JUnit 5 + Mockito
- Proteção contra path traversal
- Empacotamento executável via Spring Boot

## 🚀 Execução com Docker (recomendado)

### Pré-requisitos
- **Docker Desktop** (rodando)
- **Ollama** instalado: https://ollama.com/download

### 1. Iniciar o Ollama e baixar o modelo
Abra o app do **Ollama** (menu Iniciar → Ollama), que sobe o servidor na porta `11434`. Depois:

```powershell
ollama pull qwen2.5-coder:7b
```

> Verifique se o servidor responde: `curl.exe http://localhost:11434/api/tags`

### 2. Subir o backend

```powershell
cd c:\Users\rsimplicio\Documents\GitHub\ide_llm
docker compose up -d --build
```

### 3. Acompanhar o log
```powershell
docker logs -f ide_llm-backend
```
Espere aparecer `Started IdeLlmApplication in ... seconds`. (`Ctrl+C` apenas fecha o log.)

### 4. Testar
```powershell
# rota pública
curl.exe http://localhost:8080/api/chat/status

# rota protegida (exige o header X-API-KEY)
curl.exe -H "X-API-KEY: change-me-in-production" http://localhost:8080/api/workspace
```

### 5. Parar / reiniciar
```powershell
docker compose stop     # pausa
docker compose down     # derruba (dados ficam em .\data)
docker compose up -d    # sobe de novo (sem rebuild)
```

## 💻 Execução local (sem Docker)

Requer **Java 8+** e **Maven 3.8+**, com o Ollama rodando.

```powershell
mvn clean package
java -jar target/de-llm-java-2.0.0.jar
```

## ⚙️ Configuração

Padrões em [application.properties](src/main/resources/application.properties):

```properties
server.port=8080
server.servlet.context-path=/api

ollama.url=http://localhost:11434
ollama.model=qwen2.5-coder:7b
ollama.timeout=120

workspace.root=${user.home}/ide_llm_workspace
workspace.trash=${user.home}/.ide_llm_trash

ide.llm.api.key=change-me-in-production
ide.llm.allowed.origins=http://localhost:5173,http://127.0.0.1:5173

spring.datasource.url=jdbc:h2:file:./data/ide_llm
```

No Docker, sobrescreva via `docker-compose.yml` (ou variáveis de ambiente):

| Variável | Padrão no compose | Descrição |
|----------|-------------------|-----------|
| `OLLAMA_URL` | `http://host.docker.internal:11434` | Endereço do Ollama visto de dentro do container |
| `OLLAMA_MODEL` | `qwen2.5-coder:7b` | Modelo padrão |
| `IDE_LLM_API_KEY` | `change-me-in-production` | Valor exigido no header `X-API-KEY` |
| `WORKSPACE_ROOT` | `/data/workspace` | Pasta de arquivos do workspace |
| `WORKSPACE_TRASH` | `/data/trash` | Lixeira |
| `SPRING_DATASOURCE_URL` | `jdbc:h2:file:/data/ide_llm` | Banco H2 (persistido no volume `./data`) |

Exemplo sem editar o compose:
```powershell
$env:IDE_LLM_API_KEY = "minha-chave-forte"
docker compose up -d --build
```

## 🔌 API

Todas as rotas têm o prefixo `/api` (context-path).

| Método | Rota | Auth | Descrição |
|--------|------|------|-----------|
| GET | `/api/chat/status` | pública | Status do Ollama |
| GET | `/api/chat/models` | pública | Lista modelos disponíveis |
| POST | `/api/chat` | `X-API-KEY` | Envia um prompt ao modelo |
| POST | `/api/chat/apply` | `X-API-KEY` | Aplica alterações de arquivos |
| GET | `/api/workspace` | `X-API-KEY` | Lista o workspace |
| GET/POST/DELETE | `/api/workspace/file` | `X-API-KEY` | Lê / grava / remove arquivo |
| POST | `/api/workspace/remove` | `X-API-KEY` | Move para a lixeira |
| POST | `/api/workspace/rename` | `X-API-KEY` | Renomeia |
| POST | `/api/workspace/apply` | `X-API-KEY` | Aplica lote de alterações |
| POST | `/api/exec` | `X-API-KEY` | Executa comando (whitelist) |
| GET | `/api/exec/allowed-commands` | `X-API-KEY` | Lista comandos permitidos |
| GET/POST/DELETE | `/api/history/{conversationId}` | `X-API-KEY` | Histórico de conversas |

Exemplo de chat:
```powershell
$body = @{ prompt = "Explique o que é uma closure"; model = "qwen2.5-coder:7b" } | ConvertTo-Json
Invoke-RestMethod -Uri http://localhost:8080/api/chat -Method Post `
  -Headers @{ "X-API-KEY" = "change-me-in-production" } `
  -ContentType "application/json" -Body $body
```

## 🔐 Segurança

- Autenticação via header `X-API-KEY` (rotas públicas: `/api/chat/status`, `/api/chat/models`, `/api/actuator/health`)
- CORS restrito a `localhost:5173` / `127.0.0.1:5173`
- Whitelist de comandos (somente leitura/escrita segura)
- Comandos perigosos bloqueados: `rm`, `curl`, `wget`, `docker`, `sudo`, etc.
- Prevenção de path traversal
- Troque a `ide.llm.api.key` padrão antes de expor a aplicação

## 🧪 Testes

```powershell
mvn test
```

## 🖥️ Desktop (JavaFX)

O módulo `desktop/` (fora do build padrão) contém a interface JavaFX. Para empacotar:

```powershell
jpackage --input target --jar de-llm-java-2.0.0.jar `
  --name de_llm-java --main-class com.ide_llm.IdeLlmApplication
```

---

**Licença**: MIT
