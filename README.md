# WSDL Project Generator

A **Spring Boot** service that turns **WSDL** documents (file upload or remote URL) into a **ZIP of Java sources** using **Apache CXF** `wsdl2java` (same engine as the Maven `cxf-codegen-plugin`). It exposes a **REST API**, an optional **command-line interface**, and a **Model Context Protocol (MCP)** server so AI assistants and automation can invoke codegen in a standard way.

---

## Table of contents

1. [Why this project](#why-this-project)
2. [Features](#features)
3. [Architecture](#architecture)
4. [Technology stack](#technology-stack)
5. [Prerequisites](#prerequisites)
6. [Build and run](#build-and-run)
7. [REST API](#rest-api)
8. [Command-line interface (CLI)](#command-line-interface-cli)
9. [AI automation and MCP integration](#ai-automation-and-mcp-integration)
10. [Configuration reference](#configuration-reference)
11. [Security and remote WSDL](#security-and-remote-wsdl)
12. [Output directories](#output-directories)
13. [OpenAPI and Swagger UI](#openapi-and-swagger-ui)
14. [Testing](#testing)
15. [Troubleshooting](#troubleshooting)
16. [References](#references)

---

## Why this project

SOAP clients and services often start from a WSDL. **wsdl2java** generates portable Java types, service interfaces, and bindings. This application wraps that workflow behind:

- **Synchronous** HTTP responses (ZIP in the response body).
- **Asynchronous jobs** (accept, poll status, download ZIP).
- **CLI** for scripts and CI.
- **MCP** so **LLM hosts** (Cursor, Claude Desktop, custom agents) can call tools instead of hand-crafting HTTP or shell commands.

---

## Features

| Area | Description |
|------|-------------|
| **Codegen** | Apache CXF **4.0.5** `WSDLToJava` with configurable package, client/server stubs, `-autoNameResolution`, and `-exclude` options. |
| **Input** | Multipart **file** or JSON **`wsdlUrl`** (HTTP/HTTPS only for remote). |
| **Output** | ZIP containing **`.java`** files under the CXF output tree. |
| **Remote WSDL** | Fetched with `java.net.http.HttpClient` (timeouts, max size) before CXF runs; host allowlist supported. |
| **REST** | Sync generate, async jobs, job status, artifact download. |
| **CLI** | `codegen sync` with Picocli (no web server in CLI mode). |
| **MCP** | Spring AI MCP **WebMVC** server, **Streamable HTTP**, annotation-based **tools** aligned with [Spring AI MCP server docs](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html). |
| **Docs** | SpringDoc OpenAPI 3 UI for interactive REST testing. |

---

## Architecture

At a high level, all entry points delegate to **`WsdlCodegenService`**, which runs CXF and zips the result.

```mermaid
flowchart TB
  subgraph clients [Clients]
    Browser[Browser_or_HTTP_client]
    CLI[Picocli_CLI]
    MCPHost[MCP_host_LLM]
  end

  subgraph app [Spring_Boot_application]
    REST[REST_Controller]
    MCP[MCP_server_WebMVC]
    Svc[WsdlCodegenService]
    Jobs[JobStore_and_executor]
  end

  CXF[Apache_CXF_WSDLToJava]

  Browser --> REST
  CLI --> Svc
  MCPHost --> MCP
  REST --> Svc
  REST --> Jobs
  Jobs --> Svc
  MCP --> Svc
  Svc --> CXF
```

---

## Technology stack

| Component | Version / library |
|-----------|-------------------|
| Java | **21** |
| Spring Boot | **3.5.13** |
| Apache CXF (BOM) | **4.0.5** |
| Spring AI (BOM) | **1.1.4** (MCP server WebMVC starter) |
| Picocli | **4.7.7** |
| SpringDoc OpenAPI | **2.8.16** |

---

## Prerequisites

- **JDK 21** (or compatible runtime used by Maven).
- **Maven 3.9+** (or your IDE’s embedded Maven).

No separate Maven install is required on the server for codegen: CXF runs **in-process**.

---

## Build and run

### Build

```bash
mvn clean package
```

The executable JAR is:

```text
target/wsdl-project-generator-0.0.1-SNAPSHOT.jar
```

### Server mode (REST + MCP + Swagger)

```bash
java -jar target/wsdl-project-generator-0.0.1-SNAPSHOT.jar
```

Default HTTP port is **8080** (Spring Boot default). Set `server.port` if needed.

### CLI mode (no embedded web server)

Start with **`codegen`** as the first argument (see [Command-line interface](#command-line-interface-cli)). In this mode the **`cli`** Spring profile is active; **MCP is disabled** via [`application-cli.yaml`](src/main/resources/application-cli.yaml) so the process does not start servlet-based MCP without a web stack.

---

## REST API

Base path: **`/api/v1/wsdl`**

### Synchronous generation (ZIP in response)

| Method | Path | Content-Type | Description |
|--------|------|--------------|-------------|
| `POST` | `/generate` | `multipart/form-data` | Parts: **`file`** (required WSDL), optional **`options`** (JSON) for [`CodegenOptionsDto`](src/main/java/com/vks/wsdl/project/generator/api/dto/CodegenOptionsDto.java). |
| `POST` | `/generate` | `application/json` | Body: [`WsdlJsonGenerateRequest`](src/main/java/com/vks/wsdl/project/generator/api/dto/WsdlJsonGenerateRequest.java) (`wsdlUrl` + optional `options`). |

Response: **`200`** with **`Content-Type: application/zip`**.

### Asynchronous jobs

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/jobs` | Same inputs as `/generate`. Returns **`202 Accepted`** with JSON `{ "jobId", "status": "QUEUED" }`. |
| `GET` | `/jobs/{jobId}` | Job status: `QUEUED`, `RUNNING`, `SUCCEEDED`, `FAILED`, plus timestamps and optional error message. |
| `GET` | `/jobs/{jobId}/download` | ZIP when **`SUCCEEDED`**. **`409`** if not ready; **`404`** if unknown or artifact missing. |

### Codegen options (JSON)

Shared by multipart `options`, JSON body `options`, MCP tools, and CLI flags where applicable:

| Field | Default | Meaning |
|-------|---------|---------|
| `packageName` | (unset) | CXF `-p` |
| `generateClient` | `true` | `-client` |
| `generateServer` | `false` | `-server` |
| `autoNameResolution` | `true` | `-autoNameResolution` |
| `excludes` | `[]` | Repeated `-exclude` |

### Errors

Validation and codegen failures return **`application/problem+json`** ([RFC 7807](https://datatracker.ietf.org/doc/html/rfc7807)) when Problem Details is enabled. CXF failures may include a **`toolLog`** property with captured tool output.

---

## Command-line interface (CLI)

Picocli is used for a small subcommand tree. The JVM must receive **`codegen`** as the **first application argument** (after `java -jar …`). The app then sets **`WebApplicationType.NONE`** and profile **`cli`**.

### Examples

```bash
# Local WSDL → ZIP on disk
java -jar target/wsdl-project-generator-0.0.1-SNAPSHOT.jar codegen sync -f specs/calculator.wsdl -o generated/calculator.zip

# Remote WSDL (requires host allowlist configuration)
java -jar target/wsdl-project-generator-0.0.1-SNAPSHOT.jar codegen sync -u "https://example.com/service?wsdl" -o generated/out.zip

# Help
java -jar target/wsdl-project-generator-0.0.1-SNAPSHOT.jar codegen sync --help
```

### Useful flags

- **`-f` / `--file`**: local WSDL path (exactly one of file or URL required).
- **`-u` / `--url`**: HTTP(S) WSDL URL.
- **`-o` / `--out`**: output ZIP path (required).
- **`-p` / `--package`**: target package.
- **`--client` / `--no-client`**, **`--server`**, **`--auto-name-resolution` / `--no-auto-name-resolution`**.
- **`--exclude`**: repeatable, passed through to wsdl2java.

### Maven `spring-boot:run`

```bash
mvn -q spring-boot:run -Dspring-boot.run.arguments="codegen sync -f specs/calculator.wsdl -o generated/out.zip"
```

---

## AI automation and MCP integration

### What MCP is

The **Model Context Protocol (MCP)** standardizes how AI applications discover and call **tools**, read **resources**, and use **prompts** from a server. Spring documents the Java side in the [MCP Server Boot Starter](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html) chapter. A high-level introduction with examples appears in the Spring blog post [**Connect Your AI to Everything: Spring AI's MCP Boot Starters**](https://spring.io/blog/2025/09/16/spring-ai-mcp-intro-blog).

### How this project uses Spring AI MCP

1. **Dependency**: `spring-ai-starter-mcp-server-webmvc` (version managed by **`spring-ai-bom` `1.1.4`**).
2. **Transport**: **`STREAMABLE`** (Streamable HTTP), configurable to **`SSE`** or **`STATELESS`** per [server starter documentation](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html).
3. **Server type**: **`SYNC`** — synchronous tool methods only (matches imperative CXF usage).
4. **Annotations**: Tools are declared with **`@McpTool`** and **`@McpToolParam`** from the **`org.springaicommunity.mcp.annotation`** package (pulled in by Spring AI MCP support). See also [MCP Server Annotations](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-annotations-server.html).

Implementation class: [`WsdlCodegenMcpTools`](src/main/java/com/vks/wsdl/project/generator/mcp/WsdlCodegenMcpTools.java) (`@Profile("!cli")` so tools are not registered when running CLI-only mode).

### Exposed MCP tools

| Tool name | Purpose |
|-----------|---------|
| **`generateWsdlJavaZipFromFile`** | Path to a **local** `.wsdl` on the machine running the server → runs CXF → writes ZIP (default under `generated/mcp-exports/` if no output path is given). |
| **`generateWsdlJavaZipFromUrl`** | **HTTP(S)** WSDL URL → same pipeline; subject to the same **host allowlist** rules as the REST API. |

Return value: a small structured result (**`WsdlCodegenToolResult`**) with **`outputZipPath`**, **`sizeBytes`**, and **`status`**.

### AI automation workflows

Typical automation patterns:

1. **IDE or assistant with MCP**  
   Configure your MCP client to point at this application’s **Streamable HTTP** endpoint (base URL and path depend on the `io.modelcontextprotocol.sdk:mcp-spring-webmvc` router; use your client’s “MCP server URL” field and follow the client’s docs for Streamable HTTP vs SSE).

2. **Agent orchestration**  
   An agent can choose **`generateWsdlJavaZipFromFile`** when the WSDL is already on the server filesystem (for example checked into `specs/` in a dev container) or **`generateWsdlJavaZipFromUrl`** when a trusted catalog URL is known.

3. **Hybrid**  
   Use REST or CLI in CI to produce artifacts, and MCP in interactive sessions so the model can regenerate or compare outputs without leaving the chat.

### Protocol switching for clients

Some MCP clients only support **SSE**. The Spring AI [MCP Server Boot Starter](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html) matrix shows which starter and `spring.ai.mcp.server.protocol` value to use. For this WebMVC starter, set for example:

```yaml
spring:
  ai:
    mcp:
      server:
        protocol: SSE   # instead of STREAMABLE
```

Restart the application after changing transport.

---

## Configuration reference

Primary file: [`src/main/resources/application.yaml`](src/main/resources/application.yaml).

### Codegen and filesystem

| Property | Default | Description |
|----------|---------|-------------|
| `app.codegen.work-root` | `generated` | Root for job workspaces, MCP default exports, and sync scratch directories (relative to the process working directory unless set to an absolute path). |
| `app.codegen.job-ttl` | `1h` | How long finished job metadata and artifacts are kept before TTL cleanup. |
| `app.codegen.cleanup-interval-ms` | `60000` | How often the job store runs expiration. |
| `app.codegen.async-pool-size` | `4` | Thread pool size for async jobs. |

### Remote WSDL safety

| Property | Default | Description |
|----------|---------|-------------|
| `app.codegen.allowed-url-hosts` | `[]` | If non-empty, only these hosts (case-insensitive) may be used with **`wsdlUrl`**. |
| `app.codegen.dangerously-allow-all-remote-hosts` | `false` | If `true`, allow any HTTP(S) host (not recommended in production). |
| `app.codegen.url-connect-timeout` | `30s` | Connect timeout for the initial WSDL download. |
| `app.codegen.url-read-timeout` | `60s` | Read timeout for the download. |
| `app.codegen.max-remote-wsdl-size` | `5MB` | Maximum bytes read for the first WSDL document fetch. |

### Spring AI MCP server

| Property | Default | Description |
|----------|---------|-------------|
| `spring.ai.mcp.server.enabled` | `true` | Set to `false` in [`application-cli.yaml`](src/main/resources/application-cli.yaml) for CLI mode. |
| `spring.ai.mcp.server.type` | `SYNC` | Synchronous MCP tool registration. |
| `spring.ai.mcp.server.protocol` | `STREAMABLE` | Streamable HTTP transport. |
| `spring.ai.mcp.server.annotation-scanner.enabled` | `true` | Scans beans for MCP annotations. |

---

## Security and remote WSDL

- Only **HTTP** and **HTTPS** schemes are accepted for remote WSDLs.
- With an **empty** `allowed-url-hosts` list and **`dangerously-allow-all-remote-hosts: false`**, remote URL generation is **rejected** until you explicitly allow hosts (defense in depth against SSRF).
- Uploaded files are processed on the server; enforce authentication and network policies if this service is exposed beyond a trusted network.

---

## Output directories

With the default **`app.codegen.work-root: generated`** (ignored by Git via [`.gitignore`](.gitignore)):

| Usage | Typical location |
|-------|------------------|
| Async jobs | `generated/jobs/{uuid}/` (includes `artifact.zip` when successful). |
| MCP default ZIP (no `outputZipPath`) | `generated/mcp-exports/wsdl-gen-{uuid}.zip`. |
| Sync REST | ZIP bytes returned to the client; temporary workspace under `generated/` is removed after the request. |

The Maven **`target/`** directory is only used for the **built JAR**, not as the default location for generated ZIPs.

---

## OpenAPI and Swagger UI

With the server running:

- **Swagger UI**: `http://localhost:8080/swagger-ui.html` (or `/swagger-ui/index.html` depending on SpringDoc version).
- **OpenAPI JSON**: `http://localhost:8080/v3/api-docs`.

Use these to try multipart and JSON **`/api/v1/wsdl`** operations interactively.

---

## Testing

```bash
mvn test
```

Tests include MockMvc coverage for REST sync and async job flows, Picocli help parsing, and service-level generation using a sample WSDL under `src/test/resources/`.

---

## Troubleshooting

| Symptom | Things to check |
|---------|------------------|
| **Remote WSDL rejected** | Configure `app.codegen.allowed-url-hosts` or (only for trusted dev) `dangerously-allow-all-remote-hosts`. |
| **MCP client cannot connect** | Confirm you use a transport the client supports; try **`protocol: SSE`**. Ensure you are not accidentally starting **CLI** mode (first arg `codegen`), which disables MCP. |
| **CLI exits with non-zero** | Run `codegen sync --help`; stderr includes CXF **`toolLog`** on codegen failures. |
| **Empty ZIP or CXF errors** | WSDL may reference unreachable imports; ensure network access from the server for all referenced schemas. |

---

## References

- [Spring AI MCP Server Boot Starter](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html)
- [Spring AI MCP Server Annotations](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-annotations-server.html)
- [Spring blog: Spring AI MCP Boot Starters](https://spring.io/blog/2025/09/16/spring-ai-mcp-intro-blog)
- [Model Context Protocol specification](https://modelcontextprotocol.io/specification)
- [Apache CXF](https://cxf.apache.org/)

---

## License

See the POM and repository for license details if applicable.
