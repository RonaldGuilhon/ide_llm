# de_llm-java (Java Version)

Uma IDE local semelhante ao Cursor/VS Code com geração de código via IA executada localmente com Ollama.

## 🏗️ Arquitetura

| Camada | Tecnologia | Responsabilidade |
|--------|-----------|------------------|
| **Backend** | Java 17 + Spring Boot 2.7 | API REST, orquestração com Ollama, execução de comandos, sistema de arquivos |
| **Desktop** | JavaFX | Interface nativa (editor, explorador, chat, terminal) |
| **IA** | Ollama (`qwen2.5-coder:7b`) | Inferência local de linguagem |
| **Banco** | H2 (embutido) | Histórico de conversas |

## ✅ Correções aplicadas em relação à versão Python

- ✅ **Arquitetura única**: JavaFX para desktop + Spring Boot para backend (sem duplicação Electron/PySide6)
- ✅ **Segurança**: Spring Security + API Key + CORS restrito + whitelist de comandos + bloqueio de comandos perigosos
- ✅ **Portabilidade**: Sem caminhos hardcoded (usa `user.home`)
- ✅ **Qualidade**: JUnit 5 + Mockito + GitHub Actions CI
- ✅ **Path traversal protection**: Validação rigorosa de caminhos
- ✅ **Empacotamento nativo**: JAR via Spring Boot + jpackage

## 🚀 Instalação

### Pré-requisitos
- Java 17+
- Maven 3.8+
- Ollama (https://ollama.com/download)
- Modelo: `ollama pull qwen2.5-coder:7b`

### Build e execução

```bash
# Clonar
git clone https://github.com/seu-usuario/de_llm-java.git
cd de_llm-java/ide_llm-java

# Build
mvn clean package

# Executar backend
java -jar target/de-llm-java-2.0.0.jar

# Acessar API
# http://localhost:8080/api/ollama/status
```

### Configuração

Edite `src/main/resources/application.properties`:

```properties
ide.llm.api.key=SUA_CHAVE_SECRETA
ollama.url=http://localhost:11434
ollama.model=qwen2.5-coder:7b
workspace.root=${user.home}/de_llm_workspace
```

## 🔐 Segurança

- Autenticação via header `X-API-KEY`
- CORS restrito apenas a `localhost:5173`
- Whitelist de comandos permitidos (somente leitura/escrita segura)
- Comandos perigosos bloqueados: `rm`, `curl`, `wget`, `docker`, `sudo`, etc.
- Prevenção de path traversal
- Sem autenticação exposta na rede pública por padrão

## 🧪 Testes

```bash
mvn test
```

## 📦 CI/CD

Pipeline GitHub Actions em `.github/workflows/ci.yml` que:
1. Compila com Java 17
2. Executa testes unitários
3. Empacota JAR

## 🖥️ Desktop (JavaFX)

Empacote com:

```bash
jpackage --input target --jar de-llm-java-2.0.0.jar \
  --name de_llm-java --main-class com.ide_llm.IdeLlmApplication
```

---

**Licença**: MIT